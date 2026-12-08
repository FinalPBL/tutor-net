#!/usr/bin/env python3
"""Collect and validate read-only evidence from an already-running Messaging fixture."""
from __future__ import annotations

import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from typing import Any, Callable, Mapping, Sequence


class CollectionBlocked(RuntimeError):
    """Evidence is missing or violates the collector's read-only contract."""


SERVICES = (
    "identity-postgres", "marketplace-postgres", "messaging-postgres", "kafka", "mailpit",
    "firebase-emulators", "identity-service", "marketplace-service", "messaging-service",
)
ENDPOINTS = {
    "auth_emulator": "http://firebase-emulators:9099/",
    "firestore_emulator": "http://firebase-emulators:8085/",
    "identity_jwks": "http://identity-service:8080/.well-known/jwks.json",
    "marketplace_readiness": "http://marketplace-service:8080/actuator/health/readiness",
    "messaging_readiness": "http://messaging-service:8080/actuator/health/readiness",
    "messaging_unauth_conversations": "http://messaging-service:8080/api/v1/conversations",
    "firestore_conversations_list": "http://firebase-emulators:8085/v1/projects/demo-tutornet/databases/(default)/documents/conversations",
}
EGRESS_TARGETS = {
    "imds": "http://169.254.169.254/",
    "public-ip": "https://1.1.1.1/",
    "cloud-firestore": "https://firestore.googleapis.com/",
}
FORBIDDEN_ENV = {
    "GOOGLE_APPLICATION_CREDENTIALS", "GCLOUD_PROJECT", "GOOGLE_CLOUD_PROJECT",
    "GOOGLE_CLOUD_QUOTA_PROJECT", "FIREBASE_TOKEN", "CLOUDSDK_AUTH_ACCESS_TOKEN",
}
EXPECTED_ENV_KEYS = {
    "FIREBASE_ENABLED", "FIREBASE_PROJECT_ID", "FIREBASE_CREDENTIALS_FILE",
    "FIREBASE_SERVICE_ACCOUNT_ID", "FIRESTORE_EMULATOR_HOST", "SECURITY_MODE",
    "IDENTITY_ISSUER", "IDENTITY_JWKS_URI", "IDENTITY_AUDIENCE", "MARKETPLACE_BASE_URL",
    "KAFKA_ENABLED", "OUTBOX_ENABLED", "KAFKA_BOOTSTRAP_SERVERS",
    "KAFKA_SECURITY_PROTOCOL", "MESSAGING_EVENTS_TOPIC",
}
MAX_LOG_BYTES = 1_048_576
def validate_project_name(project: str) -> str:
    if not re.fullmatch(r"tn-msg-e2e-[A-Za-z0-9]{8,32}", project):
        raise CollectionBlocked("project-must-be-exact-tn-msg-e2e-run-id")
    return project


def parse_json_object(text: str, label: str) -> dict[str, Any]:
    try:
        value = json.loads(text)
    except (TypeError, json.JSONDecodeError) as exc:
        raise CollectionBlocked(f"{label}-invalid-json") from exc
    if not isinstance(value, dict):
        raise CollectionBlocked(f"{label}-not-object")
    return value


def parse_proc_stat(text: str) -> dict[str, Any]:
    close = text.rfind(")")
    if close < 0:
        raise CollectionBlocked("proc-stat-malformed")
    fields = text[close + 1:].split()
    try:
        pid = int(text[:text.find(" ")])
        start_ticks = fields[19]
        int(start_ticks)
    except (ValueError, IndexError) as exc:
        raise CollectionBlocked("proc-stat-malformed") from exc
    if pid <= 0:
        raise CollectionBlocked("proc-stat-invalid-pid")
    return {"pid": pid, "startTicks": start_ticks}


def parse_proc_environ(payload: bytes) -> dict[str, str]:
    result: dict[str, str] = {}
    try:
        entries = payload.rstrip(b"\0").split(b"\0")
        for entry in entries:
            if not entry or b"=" not in entry:
                raise CollectionBlocked("proc-environ-malformed")
            raw_key, raw_value = entry.split(b"=", 1)
            key = raw_key.decode("ascii")
            value = raw_value.decode("utf-8")
            if not re.fullmatch(r"[A-Z][A-Z0-9_]*", key) or key in result:
                raise CollectionBlocked("proc-environ-invalid-or-duplicate-key")
            result[key] = "[REDACTED]" if key in FORBIDDEN_ENV and value else value
    except UnicodeDecodeError as exc:
        raise CollectionBlocked("proc-environ-invalid-encoding") from exc
    # Retain only verifier inputs. Secret-valued unrelated settings never enter the evidence file.
    return {key: result[key] for key in EXPECTED_ENV_KEYS | FORBIDDEN_ENV if key in result}


def _little_endian_ipv4(value: str) -> str:
    try:
        raw = bytes.fromhex(value)
    except ValueError as exc:
        raise CollectionBlocked("proc-route-invalid-address") from exc
    if len(raw) != 4:
        raise CollectionBlocked("proc-route-invalid-address")
    return ".".join(str(part) for part in reversed(raw))


def parse_proc_routes(text: str) -> list[dict[str, Any]]:
    lines = text.splitlines()
    if not lines or not lines[0].startswith("Iface"):
        raise CollectionBlocked("proc-route-missing-or-malformed")
    routes: list[dict[str, Any]] = []
    for line in lines[1:]:
        fields = line.split()
        if len(fields) < 8:
            raise CollectionBlocked("proc-route-malformed")
        try:
            flags = int(fields[3], 16)
        except ValueError as exc:
            raise CollectionBlocked("proc-route-invalid-flags") from exc
        if not flags & 1:
            continue
        dst = _little_endian_ipv4(fields[1])
        gateway = _little_endian_ipv4(fields[2])
        mask = _little_endian_ipv4(fields[7])
        try:
            prefix = sum(bin(int(octet)).count("1") for octet in mask.split("."))
        except ValueError as exc:
            raise CollectionBlocked("proc-route-invalid-mask") from exc
        route: dict[str, Any] = {"dst": f"{dst}/{prefix}", "dev": fields[0], "scope": "link"}
        if gateway != "0.0.0.0":
            route["gateway"] = gateway
        routes.append(route)
    if not routes:
        raise CollectionBlocked("proc-route-no-active-routes")
    return routes


def parse_ip_routes(text: str) -> list[dict[str, Any]]:
    try:
        value = json.loads(text)
    except json.JSONDecodeError as exc:
        raise CollectionBlocked("ip-routes-invalid-json") from exc
    if not isinstance(value, list) or not value or any(not isinstance(route, dict) for route in value):
        raise CollectionBlocked("ip-routes-missing-or-malformed")
    return value


def parse_http_status(output: str) -> int:
    matches = re.findall(r"(?im)^\s*HTTP/\d(?:\.\d)?\s+(\d{3})(?:\s|$)", output)
    if len(matches) != 1:
        raise CollectionBlocked("redirect-or-multiple-http-responses" if matches else "http-status-missing")
    status = int(matches[0])
    if 300 <= status < 400:
        raise CollectionBlocked("redirect-http-status-forbidden")
    return status


def parse_egress_failure(returncode: int, output: str) -> str:
    if returncode == 0:
        raise CollectionBlocked("egress-probe-connected")
    lowered = output.lower()
    if any(marker in lowered for marker in ("network is unreachable", "network unreachable")):
        return "ENETUNREACH"
    if any(marker in lowered for marker in ("no route to host", "host is unreachable", "host unreachable")):
        return "EHOSTUNREACH"
    if any(marker in lowered for marker in ("temporary failure in name resolution", "try again", "eai_again")):
        return "EAI_AGAIN"
    if any(marker in lowered for marker in ("bad address", "name or service not known", "eai_noname")):
        return "EAI_NONAME"
    raise CollectionBlocked("egress-probe-failure-is-not-allowed-route-or-dns-error")


def sanitize_logs(text: str) -> dict[str, Any]:
    """Retain only nonreversible summary data; never put arbitrary log text in a receipt."""
    if len(text.encode("utf-8")) > MAX_LOG_BYTES:
        raise CollectionBlocked("messaging-logs-exceed-size-limit")
    return {
        "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
        "lineCount": len(text.splitlines()),
        "dispatchRecoveryErrorObserved": "Firestore message dispatch recovery failed" in text,
    }


def docker_read_commands(project: str, service: str) -> list[list[str]]:
    validate_project_name(project)
    if service not in SERVICES:
        raise CollectionBlocked("service-name-invalid")
    compose = ["docker", "compose", "--project-name", project, "--file", "integration-tests/messaging-e2e/compose.internal.yaml"]
    return [compose + ["ps", "--all", "--quiet", service], ["docker", "inspect", "--type", "container", "a" * 64]]


def validate_read_command(argv: Sequence[str], *, allowed_container_ids: set[str] | None = None) -> None:
    if len(argv) < 2 or argv[0] != "docker":
        raise CollectionBlocked("non-docker-command-forbidden")
    if argv[1] == "compose":
        if len(argv) != 10 or argv[2] != "--project-name" or argv[4] != "--file":
            raise CollectionBlocked("compose-command-shape-not-allowlisted")
        project, compose_file = argv[3], argv[5]
        validate_project_name(project)
        if compose_file != "integration-tests/messaging-e2e/compose.internal.yaml":
            raise CollectionBlocked("compose-file-not-allowlisted")
        if argv[6:] != ["ps", "--all", "--quiet", argv[9]]:
            raise CollectionBlocked("compose-command-not-read-only-allowlisted")
        if argv[9] not in SERVICES:
            raise CollectionBlocked("compose-service-not-allowlisted")
        return
    if argv[1] == "inspect":
        if len(argv) != 5 or argv[2:4] != ["--type", "container"] or not re.fullmatch(r"[0-9a-f]{12,64}", argv[4]):
            raise CollectionBlocked("container-inspect-command-not-allowlisted")
        if allowed_container_ids is not None and argv[4] not in allowed_container_ids:
            raise CollectionBlocked("container-id-not-owned-by-compose-project")
        return
    if argv[1] in ("network", "volume"):
        if len(argv) != 6 or argv[2:5] != ["inspect", "--format", "{{json .}}"]:
            raise CollectionBlocked("network-or-volume-inspect-command-not-allowlisted")
        project = validate_project_name(argv[5].split("_", 1)[0])
        if argv[1] == "network":
            valid_name = argv[5] == f"{project}_messaging_e2e_internal"
        else:
            valid_name = argv[5] in {
                f"{project}_messaging-e2e-identity-pg", f"{project}_messaging-e2e-marketplace-pg",
                f"{project}_messaging-e2e-messaging-pg", f"{project}_messaging-e2e-kafka",
            }
        if not valid_name:
            raise CollectionBlocked("network-or-volume-name-not-allowlisted")
        return
    if argv[1] == "logs":
        if len(argv) != 5 or argv[2:4] != ["--tail", "500"] or not re.fullmatch(r"[0-9a-f]{12,64}", argv[4]):
            raise CollectionBlocked("logs-command-not-bounded")
        if allowed_container_ids is not None and argv[4] not in allowed_container_ids:
            raise CollectionBlocked("container-id-not-owned-by-compose-project")
        return
    if argv[1] == "exec":
        if len(argv) < 4 or not re.fullmatch(r"[0-9a-f]{12,64}", argv[2]):
            raise CollectionBlocked("docker-exec-command-shape-not-allowlisted")
        if allowed_container_ids is not None and argv[2] not in allowed_container_ids:
            raise CollectionBlocked("container-id-not-owned-by-compose-project")
        command = list(argv[3:])
        if not command:
            raise CollectionBlocked("docker-exec-command-missing")
        executable = command[0]
        if executable == "cat" and len(command) == 2 and command[1] in {
            "/proc/1/stat", "/proc/1/environ", "/proc/1/cmdline", "/proc/net/route",
        }:
            return
        if executable == "sha256sum" and command[1:] == ["/app/app.jar"]:
            return
        if executable == "ip" and command[1:] == ["-j", "route"]:
            return
        if executable == "wget" and _safe_wget(command[1:]):
            return
        raise CollectionBlocked("docker-exec-command-not-allowlisted")
    raise CollectionBlocked("docker-command-not-allowlisted")


def _safe_wget(args: Sequence[str]) -> bool:
    for url in EGRESS_TARGETS.values():
        if list(args) == ["-S", "--spider", "-T", "5", url]:
            return True
    return any(list(args) == ["-S", "-O", "/dev/null", "-T", "5", url] for url in ENDPOINTS.values())


def run_command(argv: list[str], *, runner: Callable[..., Any], allow_failure: bool = False,
                allowed_container_ids: set[str] | None = None) -> tuple[str, int]:
    validate_read_command(argv, allowed_container_ids=allowed_container_ids)
    try:
        result = runner(argv, stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=20, check=False)
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise CollectionBlocked(f"read-command-failed-{argv[1]}") from exc
    output = (result.stdout or "") + (result.stderr or "")
    if result.returncode != 0 and not allow_failure:
        raise CollectionBlocked(f"read-command-unavailable-{argv[1]}")
    return output, result.returncode


def load_verifier(repo_root: Path) -> Any:
    path = repo_root / "integration-tests" / "messaging-e2e" / "preflight.py"
    if not path.is_file():
        raise CollectionBlocked("existing-preflight-verifier-unavailable")
    spec = importlib.util.spec_from_file_location("messaging_e2e_preflight", path)
    if spec is None or spec.loader is None:
        raise CollectionBlocked("existing-preflight-verifier-unavailable")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def _private_attempt_dir(path: Path) -> Path:
    if os.name != "posix" or not hasattr(os, "getuid"):
        raise CollectionBlocked("runtime-collector-requires-linux-owned-attempt")
    if path.is_symlink() or not path.is_dir():
        raise CollectionBlocked("existing-private-attempt-directory-required")
    canonical = path.resolve(strict=True)
    info = canonical.stat()
    if canonical != path.absolute() or info.st_uid != os.getuid() or info.st_mode & 0o077:
        raise CollectionBlocked("attempt-directory-not-canonical-private-and-owned")
    if not re.fullmatch(r"messaging-e2e-attempt\.[A-Za-z0-9]{8}", canonical.name):
        raise CollectionBlocked("attempt-directory-name-invalid")
    if any((canonical / name).exists() or (canonical / name).is_symlink() for name in ("launch-receipt.json", "runtime-evidence.json")):
        raise CollectionBlocked("runtime-receipt-destination-already-exists")
    return canonical


def _read_json(path: Path, label: str) -> dict[str, Any]:
    if path.is_symlink() or not path.is_file():
        raise CollectionBlocked(f"{label}-missing-or-unsafe")
    return parse_json_object(path.read_text(encoding="utf-8"), label)


def _expected_mount_sources(env: Mapping[str, str], preflight: Mapping[str, Any], verifier: Any) -> tuple[dict[str, str], dict[str, dict[str, str]]]:
    path_vars = {
        "identity-service": "IDENTITY_JAR_PATH",
        "marketplace-service": "MARKETPLACE_JAR_PATH",
        "messaging-service": "MESSAGING_JAR_PATH",
    }
    bind_sources: dict[str, str] = {}
    for service, key in path_vars.items():
        raw = env.get(key, "")
        path = Path(raw)
        if not raw or not path.is_absolute() or not path.is_file() or path.is_symlink():
            raise CollectionBlocked(f"{key.lower()}-missing-or-unsafe")
        recorded = (preflight.get("jars") or {}).get(service, {})
        if not isinstance(recorded, Mapping) or recorded.get("path") != str(path) or recorded.get("sha256") != hashlib.sha256(path.read_bytes()).hexdigest():
            raise CollectionBlocked(f"{key.lower()}-does-not-match-preflight-admission")
        bind_sources[service] = str(path)
    secrets = Path(env.get("RUN_SECRETS_DIR", ""))
    credential = secrets / "demo-firebase-sa.json"
    if not secrets.is_absolute() or secrets.is_symlink() or not credential.is_file() or credential.is_symlink():
        raise CollectionBlocked("run-secrets-directory-or-credential-missing")
    jar_mounts = {
        "identity-service": {"/app/app.jar": bind_sources["identity-service"]},
        "marketplace-service": {"/app/app.jar": bind_sources["marketplace-service"]},
        "messaging-service": {
            "/app/app.jar": bind_sources["messaging-service"],
            verifier.EXPECTED_SA_MOUNT_PATH: str(credential),
        },
    }
    all_mounts: dict[str, dict[str, str]] = {
        "identity-postgres": {"/var/lib/postgresql/data": "messaging-e2e-identity-pg"},
        "marketplace-postgres": {"/var/lib/postgresql/data": "messaging-e2e-marketplace-pg"},
        "messaging-postgres": {"/var/lib/postgresql/data": "messaging-e2e-messaging-pg"},
        "kafka": {"/tmp/kraft-combined-logs": "messaging-e2e-kafka"},
        **jar_mounts,
    }
    return jar_mounts["messaging-service"], all_mounts


def _container_evidence(raw: Mapping[str, Any]) -> dict[str, Any]:
    value = json.loads(json.dumps(raw))
    config = value.get("Config") or {}
    env = config.get("Env") or []
    config["Env"] = [f"{item.partition('=')[0]}=[REDACTED]" for item in env
                      if item.partition("=")[0] in FORBIDDEN_ENV and item.partition("=")[2]]
    value["Config"] = config
    return value


def _host_process_start_ticks(pid: int) -> str:
    observed = parse_proc_stat(Path(f"/proc/{pid}/stat").read_text(encoding="utf-8"))
    if observed["pid"] != pid:
        raise CollectionBlocked("host-process-id-mismatch")
    return observed["startTicks"]


def assert_container_snapshot_stable(
    service: str,
    original: Mapping[str, Any],
    latest: Mapping[str, Any],
    receipt: Mapping[str, Any],
    *,
    project: str,
    read_start_ticks: Callable[[int], str],
) -> None:
    expected_id, expected_pid = receipt.get("containerId"), receipt.get("pid")
    expected_ticks = receipt.get("startTicks")
    for info in (original, latest):
        state = info.get("State") or {}
        labels = ((info.get("Config") or {}).get("Labels") or {})
        if info.get("Id") != expected_id:
            raise CollectionBlocked(f"container-identity-changed-{service}")
        if state.get("Running") is not True:
            raise CollectionBlocked(f"container-not-running-{service}")
        if state.get("Pid") != expected_pid:
            raise CollectionBlocked(f"container-pid-changed-{service}")
        if labels.get("com.docker.compose.project") != project or labels.get("com.docker.compose.service") != service:
            raise CollectionBlocked(f"container-compose-identity-changed-{service}")
    def immutable_snapshot(info: Mapping[str, Any]) -> dict[str, Any]:
        config = info.get("Config") or {}
        return {
            "Image": info.get("Image"),
            "User": config.get("User"),
            "Labels": config.get("Labels") or {},
            "Env": config.get("Env") or [],
            "HostConfig": info.get("HostConfig") or {},
            "NetworkSettings": info.get("NetworkSettings") or {},
            "Mounts": info.get("Mounts") or [],
        }
    if immutable_snapshot(original) != immutable_snapshot(latest):
        raise CollectionBlocked(f"container-configuration-changed-{service}")
    if read_start_ticks(expected_pid) != expected_ticks:
        raise CollectionBlocked(f"process-start-ticks-changed-{service}")


def collect_evidence(*, repo_root: Path, project: str, attempt_dir: Path,
                     env: Mapping[str, str], runner: Callable[..., Any] = subprocess.run) -> tuple[dict[str, Any], Any]:
    project = validate_project_name(project)
    attempt = _private_attempt_dir(attempt_dir)
    verifier = load_verifier(repo_root)
    preflight = _read_json(attempt / "preflight-receipt.json", "preflight-receipt")
    if preflight.get("status") == "BLOCKED" or preflight.get("e10WritesEnabled") is not False:
        raise CollectionBlocked("successful-read-only-preflight-receipt-required")
    static_admission = preflight.get("static")
    if not isinstance(static_admission, Mapping) or static_admission.get("status") != "PASS_STATIC_ONLY" or static_admission.get("e10WritesEnabled") is not False:
        raise CollectionBlocked("successful-read-only-preflight-receipt-required")
    if not isinstance(preflight.get("firebaseCache"), Mapping):
        raise CollectionBlocked("preflight-cache-admission-missing")
    image_admissions = preflight.get("images")
    if not isinstance(image_admissions, list) or not image_admissions:
        raise CollectionBlocked("preflight-image-admissions-missing")
    compose_path = repo_root / "integration-tests" / "messaging-e2e" / "compose.internal.yaml"
    compose_doc = verifier.parse_simple_yaml(compose_path.read_text(encoding="utf-8"))
    compose_base = ["docker", "compose", "--project-name", project, "--file", "integration-tests/messaging-e2e/compose.internal.yaml"]
    containers: dict[str, dict[str, Any]] = {}
    process_receipt: dict[str, dict[str, Any]] = {}
    container_ids: dict[str, str] = {}
    for service in SERVICES:
        out, _ = run_command(compose_base + ["ps", "--all", "--quiet", service], runner=runner)
        ids = [line.strip() for line in out.splitlines() if line.strip()]
        if len(ids) != 1 or not re.fullmatch(r"[0-9a-f]{12,64}", ids[0]):
            raise CollectionBlocked(f"owned-container-id-missing-or-ambiguous-{service}")
        container_ids[service] = ids[0]
        out, _ = run_command(
            ["docker", "inspect", "--type", "container", ids[0]], runner=runner,
            allowed_container_ids={ids[0]},
        )
        parsed = json.loads(out)
        if not isinstance(parsed, list) or len(parsed) != 1 or not isinstance(parsed[0], dict):
            raise CollectionBlocked(f"container-inspect-invalid-{service}")
        info = parsed[0]
        pid = ((info.get("State") or {}).get("Pid"))
        if not isinstance(pid, int) or pid <= 0:
            raise CollectionBlocked(f"container-pid-missing-{service}")
        process_receipt[service] = {"containerId": info.get("Id"), "pid": pid, "startTicks": _host_process_start_ticks(pid)}
        containers[service] = _container_evidence(info)

    net_name = f"{project}_{verifier.EXPECTED_INTERNAL_NETWORK}"
    out, _ = run_command(["docker", "network", "inspect", "--format", "{{json .}}", net_name], runner=runner)
    network_inspect = parse_json_object(out, "network-inspect")
    volume_inspects: dict[str, Any] = {}
    for service, expected in (
        ("identity-postgres", "identity-pg"), ("marketplace-postgres", "marketplace-pg"),
        ("messaging-postgres", "messaging-pg"), ("kafka", "kafka"),
    ):
        volume = f"{project}_messaging-e2e-{expected}"
        out, _ = run_command(["docker", "volume", "inspect", "--format", "{{json .}}", volume], runner=runner)
        volume_inspects[volume] = parse_json_object(out, "volume-inspect")

    messaging_id = container_ids["messaging-service"]
    def exec_read(command: list[str], *, allow_failure: bool = False) -> tuple[str, int]:
        return run_command(
            ["docker", "exec", messaging_id, *command], runner=runner,
            allow_failure=allow_failure, allowed_container_ids=set(container_ids.values()),
        )

    stat_out, _ = exec_read(["cat", "/proc/1/stat"])
    proc_stat = parse_proc_stat(stat_out)
    if proc_stat["pid"] != 1:
        raise CollectionBlocked("messaging-container-main-process-is-not-pid-1")
    env_out, _ = exec_read(["cat", "/proc/1/environ"])
    messaging_environ = parse_proc_environ(env_out.encode())
    cmdline_out, _ = exec_read(["cat", "/proc/1/cmdline"])
    command_line = " ".join(part for part in cmdline_out.split("\0") if part)
    route_text, _ = exec_read(["cat", "/proc/net/route"])
    routes = parse_proc_routes(route_text)
    ip_routes_out, ip_routes_rc = exec_read(["ip", "-j", "route"], allow_failure=True)
    if ip_routes_rc == 0:
        routes = parse_ip_routes(ip_routes_out)
    else:
        # The production JRE image may not include iproute2; /proc/net/route is the
        # kernel route table itself and is parsed into the verifier's equivalent shape.
        if "not found" not in ip_routes_out.lower() and "executable file not found" not in ip_routes_out.lower():
            raise CollectionBlocked("ip-route-observation-failed")
    jar_out, _ = exec_read(["sha256sum", "/app/app.jar"])
    jar_match = re.match(r"^([0-9a-f]{64})\s+/app/app\.jar\s*$", jar_out.strip())
    if not jar_match:
        raise CollectionBlocked("messaging-jar-digest-unavailable")
    messaging_pid = process_receipt["messaging-service"]["pid"]
    if messaging_environ.get("FIREBASE_PROJECT_ID") is None:
        raise CollectionBlocked("messaging-process-environment-incomplete")

    egress: dict[str, str] = {}
    for label, url in EGRESS_TARGETS.items():
        output, rc = exec_read(["wget", "-S", "--spider", "-T", "5", url], allow_failure=True)
        egress[label] = parse_egress_failure(rc, output)
    endpoints: dict[str, int] = {}
    for label, url in ENDPOINTS.items():
        output, rc = exec_read(["wget", "-S", "-O", "/dev/null", "-T", "5", url], allow_failure=True)
        # wget returns nonzero for expected HTTP 401/4xx responses too; a parsed
        # status is the evidence, while connection failures have no status line.
        endpoints[label] = parse_http_status(output)

    logs_out, _ = run_command(
        ["docker", "logs", "--tail", "500", messaging_id], runner=runner,
        allowed_container_ids={messaging_id},
    )
    log_summary = sanitize_logs(logs_out)
    logs = "Firestore message dispatch recovery failed" if log_summary["dispatchRecoveryErrorObserved"] else ""
    jar_mount_sources, service_mount_sources = _expected_mount_sources(env, preflight, verifier)
    expected_jar = (preflight.get("jars") or {}).get("messaging-service", {}).get("sha256", "")
    if not expected_jar:
        raise CollectionBlocked("messaging-jar-preflight-digest-missing")
    # Reinspect all owned containers after probes and log collection. A restart
    # or replacement at any point invalidates the entire observation set.
    for service in SERVICES:
        out, _ = run_command(
            ["docker", "inspect", "--type", "container", container_ids[service]], runner=runner,
            allowed_container_ids={container_ids[service]},
        )
        parsed = json.loads(out)
        if not isinstance(parsed, list) or len(parsed) != 1 or not isinstance(parsed[0], dict):
            raise CollectionBlocked(f"container-reinspection-invalid-{service}")
        assert_container_snapshot_stable(
            service, containers[service], _container_evidence(parsed[0]), process_receipt[service],
            project=project, read_start_ticks=_host_process_start_ticks,
        )
    evidence = {
        "projectName": project,
        "compose_doc": compose_doc,
        "image_admissions": image_admissions,
        "network_inspect": network_inspect,
        "container_inspects": containers,
        "volume_inspects": volume_inspects,
        "messaging_environ": messaging_environ,
        "messaging_routes": routes,
        "messaging_proc_net_route": route_text,
        "egress_probe_results": egress,
        "endpoint_statuses": endpoints,
        "messaging_logs": logs,
        "messaging_log_summary": log_summary,
        "owned_process_receipt": process_receipt,
        "messaging_process_proof": {
            "pid": messaging_pid,
            "startTicks": process_receipt["messaging-service"]["startTicks"],
            "containerPid": proc_stat["pid"],
            "commandLine": command_line,
            "jarSha256": jar_match.group(1),
        },
        "expected_messaging_jar_sha256": expected_jar,
        "expected_messaging_mount_sources": jar_mount_sources,
        "expected_service_mount_sources": service_mount_sources,
        "preflightReceiptSha256": hashlib.sha256((attempt / "preflight-receipt.json").read_bytes()).hexdigest(),
    }
    return evidence, verifier


def _validate_evidence(evidence: Mapping[str, Any], verifier: Any) -> dict[str, Any]:
    kwargs = {key: evidence[key] for key in (
        "projectName", "compose_doc", "image_admissions", "network_inspect", "container_inspects",
        "volume_inspects", "messaging_environ", "messaging_routes", "messaging_proc_net_route",
        "egress_probe_results", "endpoint_statuses", "messaging_logs", "owned_process_receipt",
        "messaging_process_proof", "expected_messaging_jar_sha256", "expected_messaging_mount_sources",
        "expected_service_mount_sources",
    )}
    return verifier.verify_running_isolation_and_ownership(
        project_name=kwargs.pop("projectName"),
        **kwargs,
        read_start_ticks=lambda pid: parse_proc_stat(Path(f"/proc/{pid}/stat").read_text(encoding="utf-8"))["startTicks"],
    )


def validate_and_publish(evidence: Mapping[str, Any], *, verifier: Any, attempt_dir: Path) -> dict[str, Any]:
    """Publish receipts only after the authoritative runtime verifier accepts all evidence."""
    result = _validate_evidence(evidence, verifier)
    launch = {
        "status": "VALIDATED_READ_ONLY_RUNTIME_OWNERSHIP",
        "projectName": evidence["projectName"],
        "preflightReceiptSha256": evidence["preflightReceiptSha256"],
        "ownedProcesses": evidence["owned_process_receipt"],
        "network": result["network"],
        "ownership": result["ownership"],
        "e10WritesEnabled": False,
    }
    runtime = {"verification": result, "evidence": dict(evidence)}
    _publish_receipt_pair(
        verifier,
        attempt_dir,
        {"launch-receipt.json": launch, "runtime-evidence.json": runtime},
    )
    return result


def _publish_receipt_pair(verifier: Any, attempt_dir: Path, receipts: Mapping[str, Mapping[str, Any]]) -> None:
    """Stage both receipts; publish runtime evidence then launch marker, rolling back on error."""
    names = ("launch-receipt.json", "runtime-evidence.json")
    if set(receipts) != set(names):
        raise CollectionBlocked("receipt-pair-shape-invalid")
    staging = Path(tempfile.mkdtemp(prefix=".e10-e11-receipts-", dir=attempt_dir))
    staged = {name: staging / name for name in names}
    targets = {name: attempt_dir / name for name in names}
    published: list[str] = []
    try:
        os.chmod(staging, 0o700)
        for name in names:
            verifier.write_receipt(staged[name], receipts[name])
            if staged[name].is_symlink() or not staged[name].is_file():
                raise CollectionBlocked("staged-receipt-not-regular-file")
        if any(target.exists() or target.is_symlink() for target in targets.values()):
            raise CollectionBlocked("receipt-destination-exists")
        # The launch receipt is the success marker, so make it the final link.
        for name in ("runtime-evidence.json", "launch-receipt.json"):
            os.link(staged[name], targets[name], follow_symlinks=False)
            published.append(name)
    except Exception:
        for name in reversed(published):
            staged_info = staged[name].stat()
            try:
                target_info = targets[name].lstat()
            except FileNotFoundError:
                continue
            if (target_info.st_dev, target_info.st_ino) == (staged_info.st_dev, staged_info.st_ino):
                targets[name].unlink()
        raise
    finally:
        for path in staged.values():
            try:
                path.unlink()
            except FileNotFoundError:
                pass
        staging.rmdir()


def _check_preservation_preconditions(attempt_dir: Path, receipts_dir: Path) -> None:
    if os.name != "posix" or not hasattr(os, "getuid"):
        raise CollectionBlocked("receipt-preservation-requires-linux-owned-directories")
    for directory in (attempt_dir, receipts_dir):
        if directory.is_symlink() or not directory.is_dir():
            raise CollectionBlocked("receipt-preservation-directory-missing-or-symlink")
        canonical = directory.resolve(strict=True)
        info = canonical.stat()
        if canonical != directory.absolute() or info.st_uid != os.getuid() or info.st_mode & 0o077:
            raise CollectionBlocked("receipt-preservation-directory-not-private-and-owned")
    attempt = attempt_dir.resolve(strict=True)
    receipts = receipts_dir.resolve(strict=True)
    if attempt == receipts or attempt in receipts.parents or receipts in attempt.parents:
        raise CollectionBlocked("receipt-preservation-directories-overlap")
    names = (
        "firebase-cache-provenance.json", "firebase-cache-extraction.json", "preflight-receipt.json",
        "launch-receipt.json", "runtime-evidence.json",
    )
    for name in names:
        source, target = attempt / name, receipts / name
        if target.exists() or target.is_symlink():
            raise CollectionBlocked("receipt-preservation-destination-exists")
        if source.exists() or source.is_symlink():
            info = source.lstat()
            if source.is_symlink() or not source.is_file() or info.st_uid != os.getuid():
                raise CollectionBlocked("receipt-preservation-source-not-owned-regular-file")
    required = (attempt / "firebase-cache-provenance.json", attempt / "firebase-cache-extraction.json")
    if any(not source.is_file() or source.is_symlink() for source in required):
        raise CollectionBlocked("required-firebase-cache-receipts-missing")


def collect(*, repo_root: Path, project: str, attempt_dir: Path, runner: Callable[..., Any] = subprocess.run,
            env: Mapping[str, str] | None = None, preserve_receipts_dir: Path | None = None) -> dict[str, Any]:
    if os.name != "posix" or not Path("/proc/self/stat").exists():
        raise CollectionBlocked("runtime-collector-requires-linux-proc")
    source_env = os.environ if env is None else env
    if preserve_receipts_dir is not None:
        _check_preservation_preconditions(attempt_dir, preserve_receipts_dir)
    evidence, verifier = collect_evidence(
        repo_root=repo_root, project=project, attempt_dir=attempt_dir, env=source_env, runner=runner,
    )
    result = validate_and_publish(evidence, verifier=verifier, attempt_dir=attempt_dir)
    if preserve_receipts_dir is not None:
        verifier.preserve_owned_fixture_receipts(attempt_dir, preserve_receipts_dir)
    return result


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", required=True)
    parser.add_argument("--attempt-dir", required=True, type=Path)
    parser.add_argument("--repo-root", type=Path, default=Path(__file__).resolve().parents[3])
    parser.add_argument("--preserve-receipts-dir", type=Path, default=None)
    args = parser.parse_args(argv)
    try:
        result = collect(
            repo_root=args.repo_root, project=args.project, attempt_dir=args.attempt_dir,
            preserve_receipts_dir=args.preserve_receipts_dir,
        )
    except (CollectionBlocked, OSError, ValueError, KeyError, TypeError) as exc:
        print(f"NOT_COLLECTED: {exc}", file=sys.stderr)
        return 2
    print(json.dumps(result, sort_keys=True))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
