"""Image-only Deployment transaction called by deploy-staging.sh after its gates."""
from dataclasses import dataclass, replace
from datetime import datetime, timezone
import json
import re
import subprocess
import time


ROLLOUT_SECONDS = 180
REQUEST_SECONDS = 30


@dataclass(frozen=True)
class Snapshot:
    uid: str
    generation: int
    replicas: int
    index: int
    image: str


def snapshot(doc, namespace, deployment, container):
    meta, spec = doc["metadata"], doc["spec"]
    if (doc["kind"] != "Deployment" or meta["namespace"] != namespace
            or meta["name"] != deployment or meta.get("deletionTimestamp") or spec.get("paused")
            or not isinstance(meta["uid"], str) or not meta["uid"]
            or type(meta["generation"]) is not int or meta["generation"] < 1):
        raise ValueError("invalid or inactive Deployment")
    if type(spec["replicas"]) is not int or spec["replicas"] < 1:
        raise ValueError("target deployment must have at least one desired replica")
    containers = spec["template"]["spec"]["containers"]
    (index,) = (i for i, item in enumerate(containers) if item["name"] == container)
    return Snapshot(meta["uid"], meta["generation"], spec["replicas"], index, containers[index]["image"])


def image_patch(before, container, image):
    path = f"/spec/template/spec/containers/{before.index}"
    return [
        {"op": "test", "path": "/metadata/uid", "value": before.uid},
        {"op": "test", "path": "/metadata/generation", "value": before.generation},
        {"op": "test", "path": "/spec/replicas", "value": before.replicas},
        {"op": "test", "path": path + "/name", "value": container},
        {"op": "test", "path": path + "/image", "value": before.image},
        {"op": "replace", "path": path + "/image", "value": image},
    ]


def deploy(namespace, deployment, container, image, evidence):
    def record(**fields):
        for key, value in fields.items():
            print(f"{key}={value}", file=evidence, flush=True)

    def request(verb, *args, timeout=REQUEST_SECONDS):
        command = ["kubectl", "--request-timeout=15s", "-n", namespace,
                   verb, "deployment", deployment, *args, "-o", "json"]
        result = subprocess.run(command, check=True, capture_output=True, timeout=timeout)
        doc = json.loads(result.stdout)
        return snapshot(doc, namespace, deployment, container), doc.get("status", {})

    def change(before, target):
        ops = image_patch(before, container, target)
        after, _ = request("patch", "--type=json", "-p", json.dumps(ops))
        # Never infer ownership from a later GET after a lost or unexpected response.
        if after != replace(before, generation=before.generation + 1, image=target):
            raise ValueError("unconfirmed image patch")
        return after

    def wait_for(expected):
        deadline = time.monotonic() + ROLLOUT_SECONDS
        while (remaining := deadline - time.monotonic()) > 0:
            try:
                current, status = request("get", timeout=min(REQUEST_SECONDS, remaining))
            except subprocess.TimeoutExpired:
                # The rollout deadline shortened this read's normal process timeout.
                if remaining < REQUEST_SECONDS:
                    return "timeout"
                raise
            if current != expected:
                return "drift"
            observed = status.get("observedGeneration", 0)
            if observed > expected.generation:
                return "drift"
            if observed == expected.generation:
                if any(c.get("type") == "Progressing" and c.get("status") == "False"
                       and c.get("reason") == "ProgressDeadlineExceeded"
                       for c in status.get("conditions", [])):
                    return "deadline_exceeded"
                if all(status.get(key) == expected.replicas for key in
                       ("replicas", "updatedReplicas", "readyReplicas", "availableReplicas")):
                    return "completed"
            time.sleep(max(0, min(5, deadline - time.monotonic())))
        return "timeout"

    # Never emit raw API objects or command errors into the workflow artifact.
    errors = (OSError, subprocess.SubprocessError, ValueError, KeyError, TypeError, AttributeError)
    try:
        previous, _ = request("get")
        repository, digest = image.split("@")
        if not re.fullmatch(r"sha256:[0-9a-f]{64}", digest) or not re.fullmatch(
                re.escape(repository) + r"@sha256:[0-9a-f]{64}", previous.image):
            record(rollout_status="unsafe_image", rollback_status="skipped")
            return 1
    except errors:
        record(rollout_status="precondition_failed", rollback_status="skipped")
        return 1
    record(deployment_uid=previous.uid, previous_generation=previous.generation,
           previous_image=previous.image, replicas_desired=previous.replicas)
    if previous.image == image:
        record(rollout_status="no_op", rollback_status="skipped")
        return 1

    try:
        applied = change(previous, image)
    except errors:
        record(update_status="unconfirmed", rollout_status="unknown", rollback_status="skipped")
        return 1
    record(update_status="confirmed", update_generation=applied.generation)
    try:
        result = wait_for(applied)
    except errors:
        result = "unverified"
    record(rollout_status=result)
    if result == "completed":
        record(deployed_image=applied.image, replicas_ready=applied.replicas,
               replicas_available=applied.replicas, completed_utc=datetime.now(timezone.utc).isoformat())
        return 0
    if result not in ("timeout", "deadline_exceeded"):
        record(rollback_status="skipped")
        return 1

    # Pin the reverse patch to our own write, even if the last read raced another actor.
    record(rollback_started_utc=datetime.now(timezone.utc).isoformat())
    try:
        restored = change(applied, previous.image)
    except errors:
        record(rollback_status="unconfirmed")
        return 1
    record(rollback_generation=restored.generation)
    try:
        result = wait_for(restored)
    except errors:
        result = "unverified"
    if result == "completed":
        record(rollback_image=restored.image)
    record(rollback_status=result)
    return 1
