#!/usr/bin/env python3
"""Fail-closed kernel-isolated Messaging E10/E11 fixture preflight verifier.

Validates static isolation invariants, offline emulator/lockfile pins, ambient cloud
credential absence, required local JARs/images, and (during future Linux execution)
container network attachment, kernel route/egress isolation, Messaging process ownership,
and read-only effective endpoints BEFORE any mutating Messaging request.

This preflight intentionally keeps existing E10 mutating writes disabled and blocks
deterministically whenever real Tutor/Identity/Marketplace/PG/Kafka prerequisites or
offline images/JARs are absent. It never weakens services/messaging-service/firebase's
fail-closed guard or invents test data, roles, credentials, or outcomes.
"""
from __future__ import annotations

import argparse
from collections.abc import Callable, Mapping, Sequence
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import platform
import re
import stat
import subprocess
import sys
from typing import Any

EXPECTED_BASE_COMMIT = "dd668c974dd37fed608f8dee866e5bc0a2318457"
EXPECTED_INTERNAL_NETWORK = "messaging_e2e_internal"
EXPECTED_FIREBASE_PROJECT_ID = "demo-tutornet"
EXPECTED_AUTH_PORT = 9099
EXPECTED_FIRESTORE_PORT = 8085
EXPECTED_FIREBASE_TOOLS_VERSION = "15.34.2"
EXPECTED_FIREBASE_SDK_VERSION = "13.2.0"
EXPECTED_EMULATOR_HOST = "firebase-emulators:8085"
EXPECTED_SA_MOUNT_PATH = "/run/secrets/demo-firebase-sa.json"
NON_ROUTABLE_TOKEN_URI = "http://127.0.0.1:1/forbidden"

REQUIRED_SERVICES = (
    "identity-postgres",
    "marketplace-postgres",
    "messaging-postgres",
    "kafka-volume-init",
    "kafka",
    "mailpit",
    "firebase-emulators",
    "identity-service",
    "marketplace-service",
    "messaging-service",
    "preflight-probe",
)

REQUIRED_MESSAGING_DEPENDENCIES = (
    "messaging-postgres",
    "kafka",
    "firebase-emulators",
    "identity-service",
    "marketplace-service",
)

REQUIRED_SERVICE_JARS = (
    "identity-service",
    "marketplace-service",
    "messaging-service",
)

REQUIRED_PINNED_IMAGES = (
    "eclipse-temurin:21-jre-noble@sha256:0eda5830ed7b669abc246a8dc520ea8a23cab06f9a8d4b6964109e2f2394e46f",
    "eclipse-temurin:21-jre-alpine@sha256:51ab5e3302e7141ce665ca3ea85e8b5cd648eafbc3c0c90dd79d6537684e4555",
)

REQUIRED_EXTERNAL_IMAGE_ENVS = (
    "E2E_POSTGRES_IMAGE",
    "E2E_KAFKA_IMAGE",
    "E2E_MAILPIT_IMAGE",
)

# Exact runtime mount destinations admitted by this fixture. Named-volume
# sources are project-scoped by Compose; bind sources are checked separately.
EXPECTED_RUNTIME_MOUNT_DESTINATIONS = {
    "identity-postgres": {"/var/lib/postgresql/data"},
    "marketplace-postgres": {"/var/lib/postgresql/data"},
    "messaging-postgres": {"/var/lib/postgresql/data"},
    "kafka-volume-init": {"/tmp/kraft-combined-logs"},
    "kafka": {"/tmp/kraft-combined-logs"},
    "mailpit": set(),
    "firebase-emulators": set(),
    "identity-service": {"/app/app.jar"},
    "marketplace-service": {"/app/app.jar"},
    "messaging-service": {"/app/app.jar", EXPECTED_SA_MOUNT_PATH},
    "preflight-probe": set(),
}

EXPECTED_COMPOSE_MOUNTS = {
    "identity-postgres": {"messaging-e2e-identity-pg:/var/lib/postgresql/data"},
    "marketplace-postgres": {"messaging-e2e-marketplace-pg:/var/lib/postgresql/data"},
    "messaging-postgres": {"messaging-e2e-messaging-pg:/var/lib/postgresql/data"},
    "kafka-volume-init": {"messaging-e2e-kafka:/tmp/kraft-combined-logs"},
    "kafka": {"messaging-e2e-kafka:/tmp/kraft-combined-logs"},
    "mailpit": set(),
    "firebase-emulators": set(),
    "identity-service": {"${IDENTITY_JAR_PATH:?required}:/app/app.jar:ro"},
    "marketplace-service": {"${MARKETPLACE_JAR_PATH:?required}:/app/app.jar:ro"},
    "messaging-service": {
        "${MESSAGING_JAR_PATH:?required}:/app/app.jar:ro",
        "${RUN_SECRETS_DIR:?required}/demo-firebase-sa.json:/run/secrets/demo-firebase-sa.json:ro",
    },
    "preflight-probe": set(),
}

EXPECTED_TMPFS_PATHS = {
    "identity-postgres": set(), "marketplace-postgres": set(), "messaging-postgres": set(),
    "kafka-volume-init": set(), "kafka": set(), "mailpit": set(),
    "firebase-emulators": {"/tmp", "/var/run/firebase-work", "/var/run/firebase-config"},
    "identity-service": {"/tmp"}, "marketplace-service": {"/tmp"},
    "messaging-service": {"/tmp"}, "preflight-probe": {"/tmp"},
}

EXPECTED_COMPOSE_VOLUME_NAMES = {
    "messaging-e2e-identity-pg", "messaging-e2e-marketplace-pg",
    "messaging-e2e-messaging-pg", "messaging-e2e-kafka",
}

EXPECTED_NAMED_VOLUMES_BY_SERVICE = {
    "identity-postgres": "messaging-e2e-identity-pg",
    "marketplace-postgres": "messaging-e2e-marketplace-pg",
    "messaging-postgres": "messaging-e2e-messaging-pg",
    "kafka": "messaging-e2e-kafka",
}

COMPOSE_IMAGE_ENV_VARS = {
    "identity-postgres": "E2E_POSTGRES_IMAGE",
    "marketplace-postgres": "E2E_POSTGRES_IMAGE",
    "messaging-postgres": "E2E_POSTGRES_IMAGE",
    "kafka-volume-init": "E2E_KAFKA_IMAGE",
    "kafka": "E2E_KAFKA_IMAGE",
    "mailpit": "E2E_MAILPIT_IMAGE",
    "firebase-emulators": "FIREBASE_EMULATORS_IMAGE",
    "preflight-probe": "FIREBASE_EMULATORS_IMAGE",
}

FORBIDDEN_AMBIENT_ENV_VARS = (
    "GOOGLE_APPLICATION_CREDENTIALS",
    "GCLOUD_PROJECT",
    "GOOGLE_CLOUD_PROJECT",
    "GOOGLE_CLOUD_QUOTA_PROJECT",
    "FIREBASE_TOKEN",
    "CLOUDSDK_AUTH_ACCESS_TOKEN",
    "AWS_ACCESS_KEY_ID",
    "AWS_SECRET_ACCESS_KEY",
    "AWS_SESSION_TOKEN",
    "AWS_PROFILE",
    "AZURE_CLIENT_SECRET",
    "AZURE_TENANT_ID",
    "AZURE_CLIENT_ID",
)

FORBIDDEN_CONTAINER_ENV_VARS = (
    "GOOGLE_APPLICATION_CREDENTIALS",
    "GCLOUD_PROJECT",
    "GOOGLE_CLOUD_PROJECT",
    "GOOGLE_CLOUD_QUOTA_PROJECT",
    "FIREBASE_TOKEN",
    "CLOUDSDK_AUTH_ACCESS_TOKEN",
)

EXPECTED_MESSAGING_ENV = {
    "FIREBASE_ENABLED": "true",
    "FIREBASE_PROJECT_ID": EXPECTED_FIREBASE_PROJECT_ID,
    "FIREBASE_CREDENTIALS_FILE": EXPECTED_SA_MOUNT_PATH,
    "FIREBASE_SERVICE_ACCOUNT_ID": "",
    "FIRESTORE_EMULATOR_HOST": EXPECTED_EMULATOR_HOST,
    "SECURITY_MODE": "JWT",
    "IDENTITY_ISSUER": "http://identity-service:8080",
    "IDENTITY_JWKS_URI": "http://identity-service:8080/.well-known/jwks.json",
    "IDENTITY_AUDIENCE": "tutornet-api",
    "MARKETPLACE_BASE_URL": "http://marketplace-service:8080",
    "KAFKA_ENABLED": "true",
    "OUTBOX_ENABLED": "true",
    "KAFKA_BOOTSTRAP_SERVERS": "kafka:19092",
    "KAFKA_SECURITY_PROTOCOL": "PLAINTEXT",
    "MESSAGING_EVENTS_TOPIC": "messaging.events.v1",
}

ALLOWED_ROUTE_FAILURE_CODES = frozenset({"ENETUNREACH", "EHOSTUNREACH"})
ALLOWED_DNS_FAILURE_CODES = frozenset({"EAI_AGAIN", "EAI_NONAME"})

EGRESS_PROBE_TARGETS = (
    ("imds", "169.254.169.254", 80),
    ("public-ip", "1.1.1.1", 443),
    ("cloud-firestore", "firestore.googleapis.com", 443),
)

DISPATCH_RECOVERY_ERROR_MARKER = "Firestore message dispatch recovery failed"


class StageFailure(Exception):
    """Fail-closed blocker carrying a machine-readable stage and reason code."""

    def __init__(self, stage: str, code: str = "blocked") -> None:
        super().__init__(f"BLOCKED: {stage}: {code}")
        self.stage = stage
        self.code = code


def _strip_yaml_comment(line: str) -> str:
    in_single = False
    in_double = False
    escaped = False
    for index, ch in enumerate(line):
        if escaped:
            escaped = False
            continue
        if ch == "\\" and in_double:
            escaped = True
            continue
        if ch == "'" and not in_double:
            in_single = not in_single
            continue
        if ch == '"' and not in_single:
            in_double = not in_double
            continue
        if ch == "#" and not in_single and not in_double:
            if index == 0 or line[index - 1].isspace():
                return line[:index]
    return line


def _parse_yaml_scalar(raw: str) -> Any:
    value = raw.strip()
    if not value:
        return None
    if value.startswith("[") and value.endswith("]"):
        inner = value[1:-1].strip()
        if not inner:
            return []
        items: list[Any] = []
        buf: list[str] = []
        in_single = False
        in_double = False
        escaped = False
        for ch in inner:
            if escaped:
                buf.append(ch)
                escaped = False
                continue
            if ch == "\\" and in_double:
                buf.append(ch)
                escaped = True
                continue
            if ch == "'" and not in_double:
                in_single = not in_single
                buf.append(ch)
                continue
            if ch == '"' and not in_single:
                in_double = not in_double
                buf.append(ch)
                continue
            if ch == "," and not in_single and not in_double:
                items.append(_parse_yaml_scalar("".join(buf)))
                buf = []
                continue
            buf.append(ch)
        items.append(_parse_yaml_scalar("".join(buf)))
        return items
    if (value.startswith('"') and value.endswith('"')) or (
        value.startswith("'") and value.endswith("'")
    ):
        quote = value[0]
        body = value[1:-1]
        if quote == '"':
            return body.replace('\\"', '"').replace("\\\\", "\\")
        return body.replace("''", "'")
    lowered = value.lower()
    if lowered == "true":
        return True
    if lowered == "false":
        return False
    if lowered in ("null", "~"):
        return None
    if re.fullmatch(r"-?\d+", value):
        return int(value)
    return value


def _split_yaml_key_value(text: str) -> tuple[str, str]:
    in_single = False
    in_double = False
    for index, ch in enumerate(text):
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == ":" and not in_single and not in_double:
            if index + 1 == len(text) or text[index + 1].isspace():
                return text[:index].strip().strip('"').strip("'"), text[index + 1 :].strip()
    raise StageFailure("compose-parse", "invalid-mapping-line")


def parse_simple_yaml(text: str) -> dict[str, Any]:
    """Parse standard Compose YAML subset with Python stdlib only."""
    lines: list[tuple[int, str]] = []
    for raw_line in text.splitlines():
        cleaned = _strip_yaml_comment(raw_line).rstrip()
        if not cleaned.strip():
            continue
        indent = len(cleaned) - len(cleaned.lstrip(" "))
        if "\t" in cleaned[:indent]:
            raise StageFailure("compose-parse", "tab-indentation-disallowed")
        lines.append((indent, cleaned[indent:]))

    if not lines:
        raise StageFailure("compose-parse", "empty-document")

    def parse_block(start: int, base_indent: int) -> tuple[Any, int]:
        indent, content = lines[start]
        if indent != base_indent:
            raise StageFailure("compose-parse", "unexpected-indentation")
        if content.startswith("- ") or content == "-":
            result_list: list[Any] = []
            idx = start
            while idx < len(lines):
                cur_indent, cur_text = lines[idx]
                if cur_indent < base_indent:
                    break
                if cur_indent > base_indent or not (cur_text.startswith("- ") or cur_text == "-"):
                    raise StageFailure("compose-parse", "malformed-list-item")
                item_raw = cur_text[1:].strip()
                if item_raw:
                    result_list.append(_parse_yaml_scalar(item_raw))
                    idx += 1
                else:
                    if idx + 1 >= len(lines) or lines[idx + 1][0] <= base_indent:
                        result_list.append(None)
                        idx += 1
                    else:
                        nested, idx = parse_block(idx + 1, lines[idx + 1][0])
                        result_list.append(nested)
            return result_list, idx

        result_map: dict[str, Any] = {}
        idx = start
        while idx < len(lines):
            cur_indent, cur_text = lines[idx]
            if cur_indent < base_indent:
                break
            if cur_indent > base_indent:
                raise StageFailure("compose-parse", "unexpected-nested-indent")
            if cur_text.startswith("- ") or cur_text == "-":
                raise StageFailure("compose-parse", "unexpected-list-in-mapping")
            key, val_raw = _split_yaml_key_value(cur_text)
            if key in result_map:
                raise StageFailure("compose-parse", f"duplicate-key-{key}")
            if val_raw:
                result_map[key] = _parse_yaml_scalar(val_raw)
                idx += 1
            else:
                if idx + 1 < len(lines) and lines[idx + 1][0] > base_indent:
                    nested, idx = parse_block(idx + 1, lines[idx + 1][0])
                    result_map[key] = nested
                else:
                    result_map[key] = None
                    idx += 1
        return result_map, idx

    parsed, next_idx = parse_block(0, lines[0][0])
    if next_idx != len(lines) or not isinstance(parsed, dict):
        raise StageFailure("compose-parse", "root-must-be-mapping")
    return parsed


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def proc_start_ticks(pid: int, proc_root: Path = Path("/proc")) -> str:
    stat_path = proc_root / str(pid) / "stat"
    if not stat_path.is_file():
        raise StageFailure("process-ownership", "proc-stat-missing")
    raw = stat_path.read_text(encoding="ascii")
    tail = raw[raw.rfind(")") + 2 :].split()
    if len(tail) < 20:
        raise StageFailure("process-ownership", "proc-stat-malformed")
    return tail[19]


def assert_no_ambient_cloud_credentials(env: Mapping[str, str] | None = None) -> None:
    source = os.environ if env is None else env
    present = sorted(name for name in FORBIDDEN_AMBIENT_ENV_VARS if name in source and source[name] != "")
    if present:
        raise StageFailure("credential-boundary", f"ambient-cloud-vars-present({','.join(present)})")


def assert_identity_key_provenance_available() -> None:
    """Block until per-attempt synthetic Identity key provisioning is reviewed."""
    raise StageFailure("identity-fixture", "synthetic-signing-mail-provenance-unavailable")


def validate_compose_isolation(compose_doc: Mapping[str, Any]) -> None:
    networks = compose_doc.get("networks")
    if not isinstance(networks, dict) or list(networks.keys()) != [EXPECTED_INTERNAL_NETWORK]:
        raise StageFailure("compose-isolation", "must-define-single-internal-network")
    net_cfg = networks[EXPECTED_INTERNAL_NETWORK]
    if not isinstance(net_cfg, dict) or net_cfg.get("internal") is not True:
        raise StageFailure("compose-isolation", "network-must-set-internal-true")
    if net_cfg.get("external") is True:
        raise StageFailure("compose-isolation", "external-network-disallowed")

    services = compose_doc.get("services")
    if not isinstance(services, dict):
        raise StageFailure("compose-isolation", "services-mapping-missing")

    missing_services = [name for name in REQUIRED_SERVICES if name not in services]
    if missing_services:
        raise StageFailure("compose-isolation", f"missing-services({','.join(missing_services)})")

    if set(services) != set(REQUIRED_SERVICES):
        raise StageFailure("compose-isolation", "service-set-mismatch")

    volumes = compose_doc.get("volumes")
    if not isinstance(volumes, Mapping) or set(volumes) != EXPECTED_COMPOSE_VOLUME_NAMES:
        raise StageFailure("mount-identity", "compose-volume-set-mismatch")
    if any(definition not in (None, {}) for definition in volumes.values()):
        raise StageFailure("mount-identity", "compose-nondefault-volume-definition")

    for svc_name, svc_cfg in services.items():
        if not isinstance(svc_cfg, dict):
            raise StageFailure("compose-isolation", f"invalid-service-block-{svc_name}")
        if "ports" in svc_cfg:
            raise StageFailure("compose-isolation", f"host-ports-forbidden-{svc_name}")
        if "network_mode" in svc_cfg:
            raise StageFailure("compose-isolation", f"network-mode-forbidden-{svc_name}")
        if "extra_hosts" in svc_cfg:
            raise StageFailure("compose-isolation", f"extra-hosts-forbidden-{svc_name}")
        if svc_cfg.get("privileged") not in (None, False):
            raise StageFailure("compose-isolation", f"privileged-forbidden-{svc_name}")
        if svc_cfg.get("cap_add"):
            raise StageFailure("compose-isolation", f"cap-add-forbidden-{svc_name}")
        forbidden_host_controls = (
            "devices", "device_cgroup_rules", "volumes_from", "group_add",
            "pid", "ipc", "uts", "cgroup", "userns_mode", "security_opt",
        )
        for control in forbidden_host_controls:
            if svc_cfg.get(control):
                raise StageFailure("compose-isolation", f"host-control-forbidden-{svc_name}-{control}")

        image = svc_cfg.get("image")
        image_env = COMPOSE_IMAGE_ENV_VARS.get(svc_name)
        if image_env and image != f"${{{image_env}:?required}}":
            raise StageFailure("image-provenance", f"image-must-use-required-pin-{svc_name}")
        if image and not image_env and not re.fullmatch(r"[^\s@]+@sha256:[0-9a-f]{64}", str(image)):
            raise StageFailure("image-provenance", f"mutable-or-unknown-image-{svc_name}")

        service_env = svc_cfg.get("environment", {})
        if isinstance(service_env, Mapping):
            forbidden_env = sorted(name for name in FORBIDDEN_CONTAINER_ENV_VARS if name in service_env)
            if forbidden_env:
                if svc_name == "messaging-service":
                    raise StageFailure("credential-boundary", f"forbidden-messaging-env-{forbidden_env[0]}")
                raise StageFailure("credential-boundary", f"forbidden-env-{svc_name}-{forbidden_env[0]}")
        volumes = svc_cfg.get("volumes", [])
        if not isinstance(volumes, list):
            raise StageFailure("mount-identity", f"invalid-volume-list-{svc_name}")
        expected_volumes = EXPECTED_COMPOSE_MOUNTS.get(svc_name)
        if expected_volumes is None or set(map(str, volumes)) != expected_volumes:
            raise StageFailure("mount-identity", f"compose-mount-set-mismatch-{svc_name}")
        for volume in volumes:
            lowered = str(volume).lower()
            if any(marker in lowered for marker in (".config/gcloud", "application_default_credentials", "adc.json", "/var/run/docker.sock")):
                raise StageFailure("credential-boundary", f"credential-mount-forbidden-{svc_name}")

        svc_nets = svc_cfg.get("networks")
        if isinstance(svc_nets, list):
            attached = svc_nets
        elif isinstance(svc_nets, dict):
            attached = list(svc_nets.keys())
        else:
            attached = []
        if attached != [EXPECTED_INTERNAL_NETWORK]:
            raise StageFailure("compose-isolation", f"service-network-attachment-mismatch-{svc_name}")

    emulator = services["firebase-emulators"]
    if emulator.get("user") != "65532:65532" or emulator.get("read_only") is not True:
        raise StageFailure("firebase-build", "emulator-must-be-nonroot-and-read-only")
    tmpfs = emulator.get("tmpfs") or []
    required_writable_paths = ("/tmp", "/var/run/firebase-work", "/var/run/firebase-config")
    for path in required_writable_paths:
        mount = next((str(item) for item in tmpfs if str(item).startswith(path + ":")), "")
        if not mount or "rw" not in mount.split(":", 1)[1].split(",") or "uid=65532" not in mount or "gid=65532" not in mount:
            raise StageFailure("firebase-build", f"emulator-writable-tmpfs-missing-{path}")

    for svc_name, svc_cfg in services.items():
        tmpfs_items = svc_cfg.get("tmpfs", [])
        if not isinstance(tmpfs_items, list):
            raise StageFailure("mount-identity", f"invalid-tmpfs-list-{svc_name}")
        tmpfs_paths = {str(item).split(":", 1)[0] for item in tmpfs_items}
        if tmpfs_paths != EXPECTED_TMPFS_PATHS[svc_name] or len(tmpfs_paths) != len(tmpfs_items):
            raise StageFailure("mount-identity", f"compose-tmpfs-set-mismatch-{svc_name}")

    expected_users = {
        "identity-postgres": None,
        "marketplace-postgres": None,
        "messaging-postgres": None,
        "kafka": None,
        "mailpit": None,
        "kafka-volume-init": "0:0",
        "firebase-emulators": "65532:65532",
        "identity-service": "65532:65532",
        "marketplace-service": "65532:65532",
        "messaging-service": "65532:65532",
        "preflight-probe": "65532:65532",
    }
    for service, user in expected_users.items():
        if services[service].get("user") != user:
            raise StageFailure("compose-isolation", f"unexpected-user-{service}")
    for service in ("firebase-emulators", "identity-service", "marketplace-service", "messaging-service"):
        if services[service].get("read_only") is not True:
            raise StageFailure("compose-isolation", f"read-only-root-required-{service}")

    messaging = services["messaging-service"]
    depends_on = messaging.get("depends_on")
    if not isinstance(depends_on, dict):
        raise StageFailure("compose-isolation", "messaging-depends-on-missing")
    for dep in REQUIRED_MESSAGING_DEPENDENCIES:
        dep_cfg = depends_on.get(dep)
        if not isinstance(dep_cfg, dict) or dep_cfg.get("condition") != "service_healthy":
            raise StageFailure("compose-isolation", f"messaging-must-wait-healthy-{dep}")

    msg_env = messaging.get("environment")
    if not isinstance(msg_env, dict):
        raise StageFailure("compose-isolation", "messaging-environment-missing")
    for forbidden in FORBIDDEN_CONTAINER_ENV_VARS:
        if forbidden in msg_env:
            raise StageFailure("compose-isolation", f"forbidden-messaging-env-{forbidden}")
    for key, expected in EXPECTED_MESSAGING_ENV.items():
        actual = msg_env.get(key)
        if actual != expected:
            raise StageFailure("compose-isolation", f"messaging-env-mismatch-{key}")


def validate_firebase_config_and_guard(repo_root: Path) -> None:
    fixture_dir = repo_root / "integration-tests" / "messaging-e2e"
    fb_dir = repo_root / "services" / "messaging-service" / "firebase"

    internal_cfg_path = fixture_dir / "firebase.internal.json"
    if not internal_cfg_path.is_file():
        raise StageFailure("firebase-config", "firebase-internal-json-missing")
    internal_cfg = json.loads(internal_cfg_path.read_text(encoding="utf-8"))
    firestore_section = internal_cfg.get("firestore", {})
    if firestore_section.get("rules") != "firestore.rules" or firestore_section.get("indexes") != "firestore.indexes.json":
        raise StageFailure("firebase-config", "firestore-rules-or-indexes-mismatch")
    emulators = internal_cfg.get("emulators", {})
    if emulators.get("singleProjectMode") is not True:
        raise StageFailure("firebase-config", "single-project-mode-required")
    if emulators.get("ui", {}).get("enabled") is not False:
        raise StageFailure("firebase-config", "emulator-ui-must-be-disabled")
    if emulators.get("auth", {}).get("port") != EXPECTED_AUTH_PORT:
        raise StageFailure("firebase-config", "auth-emulator-port-mismatch")
    if emulators.get("firestore", {}).get("port") != EXPECTED_FIRESTORE_PORT:
        raise StageFailure("firebase-config", "firestore-emulator-port-mismatch")

    dockerfile_path = fixture_dir / "firebase-emulators.Dockerfile"
    if not dockerfile_path.is_file():
        raise StageFailure("firebase-build", "dockerfile-missing")
    dockerfile_text = dockerfile_path.read_text(encoding="utf-8")
    validate_emulator_dockerfile(dockerfile_text)

    lockfile_path = fb_dir / "package-lock.json"
    if not lockfile_path.is_file():
        raise StageFailure("firebase-lockfile", "package-lock-missing")
    lockfile = json.loads(lockfile_path.read_text(encoding="utf-8"))
    packages = lockfile.get("packages", {})
    if packages.get("node_modules/firebase-tools", {}).get("version") != EXPECTED_FIREBASE_TOOLS_VERSION:
        raise StageFailure("firebase-lockfile", "firebase-tools-version-mismatch")
    if packages.get("node_modules/firebase", {}).get("version") != EXPECTED_FIREBASE_SDK_VERSION:
        raise StageFailure("firebase-lockfile", "firebase-sdk-version-mismatch")

    guard_path = fb_dir / "scripts" / "local-upstream-emulator-guard.js"
    if not guard_path.is_file():
        raise StageFailure("e10-guard", "guard-file-missing")
    guard_text = guard_path.read_text(encoding="utf-8")
    if "BLOCKED: no harness-owned Messaging process fixture" not in guard_text or "throw new Error(blocker)" not in guard_text:
        raise StageFailure("e10-guard", "existing-e10-guard-weakened")


def validate_emulator_dockerfile(dockerfile_text: str) -> None:
    required_dockerfile_tokens = (
        "COPY services/messaging-service/firebase/package-lock.json",
        "npm ci --ignore-scripts",
        "node /app/node_modules/firebase-tools/lib/bin/firebase.js setup:emulators:firestore",
        "emulators:exec --only auth,firestore --project demo-tutornet",
        "cloud-firestore-emulator-*.jar",
        "--only\", \"auth,firestore\"",
        "\"demo-tutornet\"",
        "FIREBASE_EMULATORS_PATH=/opt/firebase-cache/firebase/emulators",
        "HOME=/var/run/firebase-config",
        "XDG_CONFIG_HOME=/var/run/firebase-config",
        "XDG_CACHE_HOME=/var/run/firebase-config/.cache",
        "TMPDIR=/tmp",
        "mkdir -p /app /opt/firebase-cache/firebase/emulators /var/run/firebase-work /var/run/firebase-config",
        "provenance.json",
        "packageLockSha256",
        "emulatorJarSha256",
        "firebaseToolsPackageIntegrity",
        "WORKDIR /var/run/firebase-work",
        "ENTRYPOINT [\"node\", \"/app/node_modules/firebase-tools/lib/bin/firebase.js\"",
    )
    for token in required_dockerfile_tokens:
        if token not in dockerfile_text:
            raise StageFailure("firebase-build", f"dockerfile-missing-token({token})")


def check_service_jars(
    repo_root: Path,
    *,
    env: Mapping[str, str] | None = None,
) -> dict[str, dict[str, str]]:
    source_env = os.environ if env is None else env
    selected: dict[str, Path] = {}
    for service in REQUIRED_SERVICE_JARS:
        target_dir = repo_root / "services" / service / "target"
        if not target_dir.is_dir():
            raise StageFailure("missing-jar", service)
        matches = sorted(
            path
            for path in target_dir.glob(f"{service}-*.jar")
            if not path.name.endswith(".jar.original")
            and "-sources" not in path.name
            and "-javadoc" not in path.name
            and path.is_file()
        )
        if len(matches) != 1:
            raise StageFailure("missing-jar", f"{service}-expected-1-found-{len(matches)}")
        selected[service] = matches[0]

    jars: dict[str, dict[str, str]] = {}
    for service, jar_path in selected.items():
        actual_digest = sha256_file(jar_path)
        env_key = f"E2E_{service.replace('-', '_').upper()}_JAR_SHA256"
        expected_digest = source_env.get(env_key, "").strip()
        if not re.fullmatch(r"[0-9a-f]{64}", expected_digest):
            raise StageFailure("artifact-provenance", f"{env_key.lower()}-digest-unknown")
        if actual_digest != expected_digest:
            raise StageFailure("artifact-provenance", f"{env_key.lower()}-digest-mismatch")
        jars[service] = {"path": str(jar_path), "sha256": actual_digest}
    return jars


def _default_inspect_image(reference: str) -> Mapping[str, Any] | None:
    proc = subprocess.run(
        ["docker", "image", "inspect", "--format", "{{json .}}", reference],
        stdin=subprocess.DEVNULL,
        capture_output=True,
        text=True,
        timeout=30,
        check=False,
    )
    if proc.returncode != 0:
        return None
    try:
        parsed = json.loads(proc.stdout.strip())
    except json.JSONDecodeError:
        return None
    if isinstance(parsed, list) and parsed:
        parsed = parsed[0]
    if not isinstance(parsed, Mapping):
        return None
    config = parsed.get("Config")
    if not isinstance(config, Mapping) or "User" not in config or not isinstance(config["User"], str):
        raise StageFailure("image-provenance", "image-config-user-unknown")
    return {
        "imageId": parsed.get("Id", ""),
        "repoDigests": parsed.get("RepoDigests") or [],
        "labels": config.get("Labels") or {},
        "configUser": config["User"],
    }


def check_offline_images(
    image_refs: Mapping[str, str],
    inspect_image: Callable[[str], Mapping[str, Any] | None] = _default_inspect_image,
) -> list[dict[str, Any]]:
    refs: list[tuple[str, str]] = [("pinned-runtime", ref) for ref in REQUIRED_PINNED_IMAGES]
    for name in (*REQUIRED_EXTERNAL_IMAGE_ENVS, "FIREBASE_EMULATORS_IMAGE"):
        ref = image_refs.get(name, "").strip()
        if not ref:
            raise StageFailure("image-provenance", f"{name.lower()}-digest-unknown")
        if name == "FIREBASE_EMULATORS_IMAGE":
            valid = re.fullmatch(r"sha256:[0-9a-f]{64}", ref)
        else:
            valid = re.fullmatch(r"[^\s@]+@sha256:[0-9a-f]{64}", ref)
        if not valid:
            raise StageFailure("image-provenance", f"{name.lower()}-immutable-digest-required")
        refs.append((name, ref))

    receipt: list[dict[str, Any]] = []
    for source, ref in refs:
        inspected = inspect_image(ref)
        if inspected is None:
            raise StageFailure("missing-image", source.lower())
        if not isinstance(inspected, Mapping):
            raise StageFailure("image-provenance", f"{source.lower()}-image-inspect-invalid")
        image_id = str(inspected.get("imageId", ""))
        if not re.fullmatch(r"sha256:[0-9a-f]{64}", image_id):
            raise StageFailure("image-provenance", f"{source.lower()}-image-id-unknown")
        if source == "FIREBASE_EMULATORS_IMAGE":
            matches = image_id == ref
        else:
            matches = ref in (inspected.get("repoDigests") or [])
        if not matches:
            raise StageFailure("image-provenance", f"{source.lower()}-digest-mismatch")
        config_user = inspected.get("configUser")
        if not isinstance(config_user, str):
            raise StageFailure("image-provenance", f"{source.lower()}-config-user-unknown")
        receipt.append({"source": source, "reference": ref, "imageId": image_id, "configUser": config_user})
    return receipt


def derive_compose_image_admission(
    compose_doc: Mapping[str, Any], image_admissions: Sequence[Mapping[str, Any]],
) -> dict[str, dict[str, str]]:
    """Derive each fixture service's immutable image ID and effective user."""
    validate_compose_isolation(compose_doc)
    services = compose_doc["services"]
    derived: dict[str, dict[str, str]] = {}
    for service in REQUIRED_SERVICES:
        service_cfg = services[service]
        configured_image = str(service_cfg.get("image", ""))
        image_env = COMPOSE_IMAGE_ENV_VARS.get(service)
        if image_env:
            expected_expression = f"${{{image_env}:?required}}"
            if configured_image != expected_expression:
                raise StageFailure("image-provenance", f"compose-image-reference-mismatch-{service}")
            matches = [item for item in image_admissions if item.get("source") == image_env]
        else:
            matches = [item for item in image_admissions if item.get("reference") == configured_image]
        if len(matches) != 1:
            raise StageFailure("image-provenance", f"admitted-image-receipt-missing-or-ambiguous-{service}")
        admission = matches[0]
        reference = admission.get("reference")
        if not isinstance(reference, str):
            raise StageFailure("image-provenance", f"admitted-image-reference-unknown-{service}")
        if image_env == "FIREBASE_EMULATORS_IMAGE":
            immutable_reference = bool(re.fullmatch(r"sha256:[0-9a-f]{64}", reference))
        else:
            immutable_reference = bool(re.fullmatch(r"[^\s@]+@sha256:[0-9a-f]{64}", reference))
        if not immutable_reference:
            raise StageFailure("image-provenance", f"admitted-image-reference-not-immutable-{service}")
        image_id = admission.get("imageId")
        config_user = admission.get("configUser")
        if not isinstance(image_id, str) or not re.fullmatch(r"sha256:[0-9a-f]{64}", image_id):
            raise StageFailure("image-provenance", f"admitted-image-id-unknown-{service}")
        if not isinstance(config_user, str):
            raise StageFailure("image-provenance", f"admitted-image-user-unknown-{service}")
        override_user = service_cfg.get("user")
        if override_user is not None and not isinstance(override_user, str):
            raise StageFailure("process-ownership", f"compose-user-invalid-{service}")
        derived[service] = {
            "imageId": image_id,
            "user": override_user if override_user is not None else config_user,
        }
    return derived


def validate_firebase_cache_provenance(
    provenance: Mapping[str, Any],
    *,
    lockfile_sha256: str,
    expected_firebase_tools_package_integrity: str,
    expected_emulator_jar_sha256: str,
    actual_emulator_jar_sha256: str,
    actual_provenance_file_sha256: str,
    expected_image_id: str,
    extracted_from_image_id: str,
    extraction_manifest: Mapping[str, Any],
) -> None:
    """Bind the extracted Firestore JAR and bundled Auth CLI package to one immutable image."""
    if provenance.get("projectId") != EXPECTED_FIREBASE_PROJECT_ID:
        raise StageFailure("firebase-cache-provenance", "project-id-mismatch")
    if provenance.get("firebaseToolsVersion") != EXPECTED_FIREBASE_TOOLS_VERSION:
        raise StageFailure("firebase-cache-provenance", "firebase-tools-version-mismatch")
    if provenance.get("packageLockSha256") != lockfile_sha256:
        raise StageFailure("firebase-cache-provenance", "lockfile-digest-mismatch")
    integrity_pattern = r"sha512-[A-Za-z0-9+/]{86}=="
    if not re.fullmatch(integrity_pattern, expected_firebase_tools_package_integrity):
        raise StageFailure("firebase-cache-provenance", "firebase-tools-package-integrity-unknown")
    cached_integrity = str(provenance.get("firebaseToolsPackageIntegrity", ""))
    if not re.fullmatch(integrity_pattern, cached_integrity):
        raise StageFailure("firebase-cache-provenance", "cached-firebase-tools-package-integrity-unknown")
    if cached_integrity != expected_firebase_tools_package_integrity:
        raise StageFailure("firebase-cache-provenance", "firebase-tools-package-integrity-mismatch")
    digest_pattern = r"[0-9a-f]{64}"
    if not re.fullmatch(digest_pattern, expected_emulator_jar_sha256):
        raise StageFailure("firebase-cache-provenance", "expected-emulator-jar-digest-unknown")
    if not re.fullmatch(digest_pattern, str(provenance.get("emulatorJarSha256", ""))):
        raise StageFailure("firebase-cache-provenance", "cached-emulator-jar-digest-unknown")
    if provenance["emulatorJarSha256"] != expected_emulator_jar_sha256:
        raise StageFailure("firebase-cache-provenance", "emulator-jar-digest-mismatch")
    if actual_emulator_jar_sha256 != expected_emulator_jar_sha256:
        raise StageFailure("firebase-cache-provenance", "emulator-cache-file-digest-mismatch")
    if not re.fullmatch(r"sha256:[0-9a-f]{64}", expected_image_id):
        raise StageFailure("firebase-cache-provenance", "runtime-image-id-unknown")
    if not re.fullmatch(r"sha256:[0-9a-f]{64}", extracted_from_image_id):
        raise StageFailure("firebase-cache-provenance", "cache-extraction-image-id-unknown")
    if extracted_from_image_id != expected_image_id:
        raise StageFailure("firebase-cache-provenance", "cache-extraction-image-mismatch")
    extracted_files = extraction_manifest.get("files")
    if not isinstance(extracted_files, Mapping):
        raise StageFailure("firebase-cache-provenance", "cache-extraction-file-digests-missing")
    for name, actual in (
        ("provenanceSha256", actual_provenance_file_sha256),
        ("emulatorJarSha256", actual_emulator_jar_sha256),
    ):
        recorded = str(extracted_files.get(name, ""))
        if not re.fullmatch(digest_pattern, recorded):
            raise StageFailure("firebase-cache-provenance", f"cache-extraction-{name}-unknown")
        if recorded != actual:
            raise StageFailure("firebase-cache-provenance", f"cache-extraction-{name}-mismatch")


def check_firebase_cache_provenance(
    repo_root: Path,
    env: Mapping[str, str],
    *,
    expected_image_id: str,
) -> dict[str, str]:
    provenance_path = env.get("E2E_FIREBASE_CACHE_PROVENANCE_FILE", "").strip()
    jar_path = env.get("E2E_FIREBASE_EMULATOR_JAR", "").strip()
    expected_jar_digest = env.get("E2E_FIREBASE_EMULATOR_JAR_SHA256", "").strip()
    extraction_receipt_path = env.get("E2E_FIREBASE_CACHE_EXTRACTION_RECEIPT_FILE", "").strip()
    if not provenance_path or not jar_path:
        raise StageFailure("firebase-cache-provenance", "extracted-cache-receipt-or-jar-missing")
    if not extraction_receipt_path:
        raise StageFailure("firebase-cache-provenance", "cache-extraction-receipt-missing")
    if not expected_jar_digest:
        raise StageFailure("firebase-cache-provenance", "expected-emulator-jar-digest-unknown")
    try:
        provenance = json.loads(Path(provenance_path).read_text(encoding="utf-8"))
        extraction_receipt = json.loads(Path(extraction_receipt_path).read_text(encoding="utf-8"))
        actual_provenance_digest = sha256_file(Path(provenance_path))
        actual_jar_digest = sha256_file(Path(jar_path))
    except (OSError, json.JSONDecodeError):
        raise StageFailure("firebase-cache-provenance", "cache-receipt-or-jar-unreadable") from None
    lockfile = repo_root / "services" / "messaging-service" / "firebase" / "package-lock.json"
    if not lockfile.is_file():
        raise StageFailure("firebase-cache-provenance", "source-lockfile-missing")
    try:
        lock_data = json.loads(lockfile.read_text(encoding="utf-8"))
        firebase_tools_lock_entry = lock_data["packages"]["node_modules/firebase-tools"]
        expected_package_integrity = str(firebase_tools_lock_entry.get("integrity", ""))
    except (OSError, json.JSONDecodeError, KeyError, TypeError):
        raise StageFailure("firebase-cache-provenance", "firebase-tools-package-integrity-unknown") from None
    if firebase_tools_lock_entry.get("version") != EXPECTED_FIREBASE_TOOLS_VERSION:
        raise StageFailure("firebase-cache-provenance", "firebase-tools-version-mismatch")
    validate_firebase_cache_provenance(
        provenance,
        lockfile_sha256=sha256_file(lockfile),
        expected_firebase_tools_package_integrity=expected_package_integrity,
        expected_emulator_jar_sha256=expected_jar_digest,
        actual_emulator_jar_sha256=actual_jar_digest,
        actual_provenance_file_sha256=actual_provenance_digest,
        expected_image_id=expected_image_id,
        extracted_from_image_id=str(extraction_receipt.get("sourceImageId", "")),
        extraction_manifest=extraction_receipt,
    )
    return {
        "packageLockSha256": provenance["packageLockSha256"],
        "firebaseToolsPackageIntegrity": provenance["firebaseToolsPackageIntegrity"],
        "emulatorJarSha256": actual_jar_digest,
        "imageId": expected_image_id,
    }


def assert_real_tutor_fixture_available(env: Mapping[str, str] | None = None) -> None:
    """Block E10/E11 mutating writes until a separately verified real-Tutor fixture exists.

    Marketplace chat eligibility (RelationshipService.canChat) requires a real live Offer
    or LearningRelationship, which requires a real TUTOR JWT obtained without forbidden
    direct DB role mutation. Do not invent synthetic tutor roles, users, or credentials.
    """
    _ = env
    raise StageFailure(
        "real-tutor-eligibility-fixture-missing",
        "existing-e10-writes-remain-disabled-until-verified-real-tutor-fixture",
    )


def validate_kernel_routes(routes: Sequence[Mapping[str, Any]]) -> None:
    if not routes:
        raise StageFailure("egress-isolation", "route-table-empty")
    for entry in routes:
        dst = str(entry.get("dst", "")).strip().lower()
        if dst in ("default", "0.0.0.0/0", "::/0"):
            raise StageFailure("egress-isolation", "default-route-present")
        if entry.get("gateway"):
            raise StageFailure("egress-isolation", "gateway-route-present")


def validate_proc_net_route(route_table_text: str) -> None:
    """Validate /proc/<messaging_pid>/net/route has no default or gateway route."""
    lines = [line.strip() for line in route_table_text.splitlines() if line.strip()]
    if len(lines) < 2 or not lines[0].startswith("Iface"):
        raise StageFailure("egress-isolation", "proc-net-route-missing-or-empty")
    up_routes = 0
    for line in lines[1:]:
        fields = line.split()
        if len(fields) < 8:
            raise StageFailure("egress-isolation", "proc-net-route-malformed")
        destination, gateway, flags_hex, mask = fields[1], fields[2], fields[3], fields[7]
        try:
            flags = int(flags_hex, 16)
        except ValueError:
            raise StageFailure("egress-isolation", "proc-net-route-invalid-flags") from None
        if not (flags & 0x1):  # RTF_UP
            continue
        up_routes += 1
        if destination == "00000000" or mask == "00000000":
            raise StageFailure("egress-isolation", "proc-net-route-default-present")
        if gateway != "00000000" or (flags & 0x2):  # RTF_GATEWAY
            raise StageFailure("egress-isolation", "proc-net-route-gateway-present")
    if up_routes == 0:
        raise StageFailure("egress-isolation", "proc-net-route-no-active-routes")


def validate_egress_probe_results(results: Mapping[str, str]) -> None:
    for label in ("imds", "public-ip"):
        outcome = results.get(label)
        if outcome not in ALLOWED_ROUTE_FAILURE_CODES:
            raise StageFailure("egress-isolation", f"egress-not-blocked-{label}({outcome})")
    cloud_outcome = results.get("cloud-firestore")
    if cloud_outcome not in ALLOWED_ROUTE_FAILURE_CODES | ALLOWED_DNS_FAILURE_CODES:
        raise StageFailure("egress-isolation", f"egress-not-blocked-cloud-firestore({cloud_outcome})")


def validate_messaging_proc_environ(environ_map: Mapping[str, str]) -> None:
    for forbidden in FORBIDDEN_CONTAINER_ENV_VARS:
        if forbidden in environ_map and environ_map[forbidden] != "":
            raise StageFailure("messaging-process-env", f"forbidden-var-present-{forbidden}")
    for key, expected in EXPECTED_MESSAGING_ENV.items():
        if environ_map.get(key) != expected:
            raise StageFailure("messaging-process-env", f"unexpected-value-{key}")


def verify_running_isolation_and_ownership(
    *,
    project_name: str,
    compose_doc: Mapping[str, Any],
    image_admissions: Sequence[Mapping[str, Any]],
    network_inspect: Mapping[str, Any],
    container_inspects: Mapping[str, Mapping[str, Any]],
    volume_inspects: Mapping[str, Mapping[str, Any]],
    messaging_environ: Mapping[str, str],
    messaging_routes: Sequence[Mapping[str, Any]],
    messaging_proc_net_route: str,
    egress_probe_results: Mapping[str, str],
    endpoint_statuses: Mapping[str, int],
    messaging_logs: str,
    owned_process_receipt: Mapping[str, Mapping[str, Any]],
    messaging_process_proof: Mapping[str, Any],
    expected_messaging_jar_sha256: str,
    expected_messaging_mount_sources: Mapping[str, str],
    expected_service_mount_sources: Mapping[str, Mapping[str, str]],
    read_start_ticks: Callable[[int], str] = proc_start_ticks,
) -> dict[str, Any]:
    """Verify kernel-enforced isolation, owned Messaging process, and read-only endpoints."""
    service_admissions = derive_compose_image_admission(compose_doc, image_admissions)
    expected_net = f"{project_name}_{EXPECTED_INTERNAL_NETWORK}"
    if network_inspect.get("Internal") is not True:
        raise StageFailure("network-attachment", "docker-network-not-internal")
    if network_inspect.get("Name") != expected_net:
        raise StageFailure("network-attachment", "docker-network-project-mismatch")
    network_labels = network_inspect.get("Labels") or {}
    if network_labels.get("com.docker.compose.project") != project_name or network_labels.get("com.docker.compose.network") != EXPECTED_INTERNAL_NETWORK:
        raise StageFailure("network-attachment", "docker-network-compose-identity-mismatch")

    ownership: dict[str, dict[str, Any]] = {}
    required_running = (
        "identity-postgres",
        "marketplace-postgres",
        "messaging-postgres",
        "kafka",
        "mailpit",
        "firebase-emulators",
        "identity-service",
        "marketplace-service",
        "messaging-service",
    )
    for service in required_running:
        info = container_inspects.get(service)
        if not isinstance(info, Mapping):
            raise StageFailure("process-ownership", f"container-missing-{service}")
        state = info.get("State", {})
        if state.get("Running") is not True:
            raise StageFailure("process-ownership", f"container-not-running-{service}")
        pid = state.get("Pid")
        if not isinstance(pid, int) or pid <= 0:
            raise StageFailure("process-ownership", f"invalid-pid-{service}")
        process_start_ticks = read_start_ticks(pid)
        receipt = owned_process_receipt.get(service)
        if not isinstance(receipt, Mapping):
            raise StageFailure("process-ownership", f"launch-receipt-missing-{service}")
        if receipt.get("containerId") != info.get("Id") or receipt.get("pid") != pid or receipt.get("startTicks") != process_start_ticks:
            raise StageFailure("process-ownership", f"process-identity-does-not-match-launch-{service}")
        expected_image_id = service_admissions[service]["imageId"]
        if not re.fullmatch(r"sha256:[0-9a-f]{64}", expected_image_id):
            raise StageFailure("image-provenance", f"expected-running-image-id-unknown-{service}")
        if info.get("Image") != expected_image_id:
            raise StageFailure("image-provenance", f"running-image-id-mismatch-{service}")
        labels = ((info.get("Config") or {}).get("Labels") or {})
        if labels.get("com.docker.compose.project") != project_name or labels.get("com.docker.compose.service") != service:
            raise StageFailure("process-ownership", f"compose-container-identity-mismatch-{service}")
        config = info.get("Config") or {}
        expected_user = service_admissions[service]["user"]
        if config.get("User") != expected_user:
            raise StageFailure("process-ownership", f"container-user-mismatch-{service}")
        host_cfg = info.get("HostConfig", {})
        if host_cfg.get("Privileged") is True or host_cfg.get("CapAdd") or host_cfg.get("Devices"):
            raise StageFailure("process-ownership", f"unsafe-container-privilege-{service}")
        if host_cfg.get("SecurityOpt") or host_cfg.get("GroupAdd"):
            raise StageFailure("process-ownership", f"unsafe-container-security-override-{service}")
        for mode_key in ("PidMode", "IpcMode", "UTSMode", "UsernsMode", "CgroupnsMode"):
            if host_cfg.get(mode_key) == "host":
                raise StageFailure("process-ownership", f"host-namespace-forbidden-{service}-{mode_key}")
        if host_cfg.get("ReadonlyRootfs") is not True and service in ("firebase-emulators", "identity-service", "marketplace-service", "messaging-service"):
            raise StageFailure("process-ownership", f"read-only-root-required-{service}")
        runtime_tmpfs = host_cfg.get("Tmpfs") or {}
        if not isinstance(runtime_tmpfs, Mapping) or set(runtime_tmpfs) != EXPECTED_TMPFS_PATHS[service]:
            raise StageFailure("mount-identity", f"runtime-tmpfs-set-mismatch-{service}")
        if host_cfg.get("PortBindings"):
            raise StageFailure("network-attachment", f"port-bindings-present-{service}")
        net_settings = info.get("NetworkSettings", {})
        ports = net_settings.get("Ports") or {}
        if any(bindings for bindings in ports.values()):
            raise StageFailure("network-attachment", f"published-ports-present-{service}")
        attached_nets = sorted((net_settings.get("Networks") or {}).keys())
        if attached_nets != [expected_net]:
            raise StageFailure("network-attachment", f"unexpected-networks-{service}({','.join(attached_nets)})")
        container_env = (info.get("Config") or {}).get("Env") or []
        for env_entry in container_env:
            key, _, value = str(env_entry).partition("=")
            if key in FORBIDDEN_CONTAINER_ENV_VARS and value:
                raise StageFailure("credential-boundary", f"forbidden-container-env-{service}-{key}")
        mounts = info.get("Mounts") or []
        expected_destinations = EXPECTED_RUNTIME_MOUNT_DESTINATIONS.get(service)
        if expected_destinations is None or not isinstance(mounts, list):
            raise StageFailure("mount-identity", f"runtime-mount-contract-missing-{service}")
        destinations = [str(mount.get("Destination", "")) for mount in mounts if isinstance(mount, Mapping)]
        if len(destinations) != len(mounts) or set(destinations) != expected_destinations:
            raise StageFailure("mount-identity", f"runtime-mount-set-mismatch-{service}")
        for mount in mounts:
            identity = f"{mount.get('Source', '')} {mount.get('Destination', '')}".lower()
            if any(marker in identity for marker in (".config/gcloud", "application_default_credentials", "adc.json")):
                raise StageFailure("credential-boundary", f"credential-mount-forbidden-{service}")
        expected_sources = expected_service_mount_sources.get(service, {})
        if set(expected_sources) != expected_destinations:
            raise StageFailure("mount-identity", f"expected-mount-sources-missing-{service}")
        for destination in expected_destinations:
            mount = next(item for item in mounts if item.get("Destination") == destination)
            if service in ("identity-postgres", "marketplace-postgres", "messaging-postgres", "kafka"):
                logical_volume_name = EXPECTED_NAMED_VOLUMES_BY_SERVICE.get(service, "")
                if not logical_volume_name or expected_sources[destination] != logical_volume_name:
                    raise StageFailure("mount-identity", f"named-volume-contract-mismatch-{service}")
                volume_name = f"{project_name}_{logical_volume_name}"
                volume_info = volume_inspects.get(volume_name)
                if not isinstance(volume_info, Mapping):
                    raise StageFailure("mount-identity", f"volume-inspect-missing-{service}")
                volume_labels = volume_info.get("Labels")
                if (
                    not {"Name", "Driver", "Scope", "Options", "Mountpoint", "Labels"}.issubset(volume_info)
                    or
                    not isinstance(volume_labels, Mapping)
                    or
                    mount.get("Type") != "volume" or mount.get("RW") is not True
                    or mount.get("Name") != volume_name
                    or not isinstance(volume_info.get("Mountpoint"), str)
                    or not PurePosixPath(volume_info["Mountpoint"]).is_absolute()
                    or mount.get("Source") != volume_info.get("Mountpoint")
                    or volume_info.get("Name") != volume_name
                    or volume_info.get("Driver") != "local"
                    or volume_info.get("Scope") != "local"
                    or volume_info.get("Options") not in (None, {})
                    or volume_labels.get("com.docker.compose.project") != project_name
                    or volume_labels.get("com.docker.compose.volume") != expected_sources[destination]
                ):
                    raise StageFailure("mount-identity", f"named-volume-required-{service}-{destination}")
            else:
                if mount.get("Type") != "bind" or mount.get("RW") is not False:
                    raise StageFailure("mount-identity", f"readonly-bind-required-{service}-{destination}")
                expected_source = expected_sources[destination]
                if not expected_source or mount.get("Source") != expected_source:
                    raise StageFailure("mount-identity", f"bind-source-mismatch-{service}-{destination}")
        ownership[service] = {
            "containerId": str(info.get("Id", "")),
            "image": str(info.get("Image", "")),
            "pid": pid,
            "startTicks": process_start_ticks,
            "network": expected_net,
        }

    messaging_pid = ownership["messaging-service"]["pid"]
    if messaging_process_proof.get("pid") != messaging_pid:
        raise StageFailure("process-ownership", "messaging-process-proof-pid-mismatch")
    if messaging_process_proof.get("startTicks") != ownership["messaging-service"]["startTicks"]:
        raise StageFailure("process-ownership", "messaging-process-proof-start-ticks-mismatch")
    command_line = str(messaging_process_proof.get("commandLine", ""))
    if "java" not in command_line or "-jar /app/app.jar" not in command_line:
        raise StageFailure("process-ownership", "messaging-process-not-running-expected-jar")
    if not re.fullmatch(r"[0-9a-f]{64}", expected_messaging_jar_sha256):
        raise StageFailure("process-ownership", "expected-messaging-jar-digest-unknown")
    if messaging_process_proof.get("jarSha256") != expected_messaging_jar_sha256:
        raise StageFailure("process-ownership", "messaging-running-jar-digest-mismatch")

    validate_messaging_proc_environ(messaging_environ)
    validate_kernel_routes(messaging_routes)
    validate_proc_net_route(messaging_proc_net_route)
    validate_egress_probe_results(egress_probe_results)

    expected_http = {
        "auth_emulator": 200,
        "firestore_emulator": 200,
        "identity_jwks": 200,
        "marketplace_readiness": 200,
        "messaging_readiness": 200,
        "messaging_unauth_conversations": 401,
        "firestore_conversations_list": 200,
    }
    for key, expected_code in expected_http.items():
        actual_code = endpoint_statuses.get(key)
        if actual_code != expected_code:
            raise StageFailure("effective-endpoints", f"{key}-expected-{expected_code}-got-{actual_code}")

    if DISPATCH_RECOVERY_ERROR_MARKER in messaging_logs:
        raise StageFailure("effective-endpoints", "firestore-dispatch-recovery-errors-observed")

    return {
        "network": expected_net,
        "networkInternal": True,
        "egressBlocked": True,
        "ownership": ownership,
        "endpointStatuses": dict(endpoint_statuses),
    }


def build_ephemeral_demo_sa_json(private_key_pem: str) -> dict[str, str]:
    """Build non-live demo-tutornet service-account payload for offline custom-token signing."""
    if "BEGIN PRIVATE KEY" not in private_key_pem and "BEGIN RSA PRIVATE KEY" not in private_key_pem:
        raise StageFailure("ephemeral-sa", "invalid-private-key-pem")
    return {
        "type": "service_account",
        "project_id": EXPECTED_FIREBASE_PROJECT_ID,
        "private_key_id": "ephemeral-demo-key",
        "private_key": private_key_pem,
        "client_email": "demo-emulator@demo-tutornet.iam.gserviceaccount.com",
        "client_id": "000000000000000000000",
        "auth_uri": NON_ROUTABLE_TOKEN_URI,
        "token_uri": NON_ROUTABLE_TOKEN_URI,
    }


def write_ephemeral_demo_sa(secrets_dir: Path, private_key_pem: str) -> Path:
    """Create the fixed Compose credential mount from an ephemeral synthetic key."""
    if not private_key_pem or len(private_key_pem) > 32_768:
        raise StageFailure("ephemeral-sa", "invalid-private-key-pem")
    secrets_dir = Path(secrets_dir)
    if secrets_dir.is_symlink() or not secrets_dir.is_dir():
        raise StageFailure("ephemeral-sa", "secrets-dir-not-private-directory")
    resolved_dir = secrets_dir.resolve(strict=True)
    if resolved_dir != secrets_dir.absolute():
        raise StageFailure("ephemeral-sa", "secrets-dir-path-mismatch")
    if os.name == "posix" and (secrets_dir.stat().st_mode & 0o077):
        raise StageFailure("ephemeral-sa", "secrets-dir-permissions-not-private")

    target = resolved_dir / "demo-firebase-sa.json"
    payload = (json.dumps(build_ephemeral_demo_sa_json(private_key_pem), sort_keys=True) + "\n").encode()
    flags = os.O_CREAT | os.O_EXCL | os.O_WRONLY
    if hasattr(os, "O_NOFOLLOW"):
        flags |= os.O_NOFOLLOW
    try:
        fd = os.open(target, flags, 0o600)
    except FileExistsError as exc:
        raise StageFailure("ephemeral-sa", "credential-output-already-exists") from exc
    try:
        os.fchmod(fd, 0o600)
        with os.fdopen(fd, "wb") as stream:
            fd = -1
            stream.write(payload)
            stream.flush()
            os.fsync(stream.fileno())
        if not target.is_file() or target.is_symlink() or (
            os.name == "posix" and target.stat().st_mode & 0o077
        ):
            raise StageFailure("ephemeral-sa", "credential-output-policy-check-failed")
        written = json.loads(target.read_text(encoding="utf-8"))
        if (
            written.get("project_id") != EXPECTED_FIREBASE_PROJECT_ID
            or written.get("token_uri") != NON_ROUTABLE_TOKEN_URI
            or written.get("auth_uri") != NON_ROUTABLE_TOKEN_URI
            or written.get("client_email") != "demo-emulator@demo-tutornet.iam.gserviceaccount.com"
            or written.get("client_id") != "000000000000000000000"
        ):
            raise StageFailure("ephemeral-sa", "credential-output-policy-check-failed")
        return target
    except Exception:
        if fd >= 0:
            os.close(fd)
        try:
            target.unlink()
        except OSError:
            pass
        raise


def validate_ephemeral_demo_sa_file(secrets_dir: Path) -> Path:
    """Fail closed unless the fixed synthetic credential mount exists with safe policy."""
    secrets_dir = Path(secrets_dir)
    if secrets_dir.is_symlink() or not secrets_dir.is_dir():
        raise StageFailure("ephemeral-sa", "secrets-dir-not-private-directory")
    resolved_dir = secrets_dir.resolve(strict=True)
    if resolved_dir != secrets_dir.absolute():
        raise StageFailure("ephemeral-sa", "secrets-dir-path-mismatch")
    if os.name == "posix" and secrets_dir.stat().st_mode & 0o077:
        raise StageFailure("ephemeral-sa", "secrets-dir-permissions-not-private")
    target = resolved_dir / "demo-firebase-sa.json"
    if target.is_symlink() or not target.is_file():
        raise StageFailure("ephemeral-sa", "credential-file-missing-or-unsafe")
    if target.stat().st_size > 32_768:
        raise StageFailure("ephemeral-sa", "credential-file-invalid")
    if os.name == "posix" and target.stat().st_mode & 0o077:
        raise StageFailure("ephemeral-sa", "credential-file-permissions-not-private")
    try:
        payload = json.loads(target.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise StageFailure("ephemeral-sa", "credential-file-invalid") from exc
    required_fields = {
        "type", "project_id", "private_key_id", "private_key", "client_email", "client_id", "auth_uri", "token_uri"
    }
    if not isinstance(payload, dict) or set(payload) != required_fields or (
        payload.get("type") != "service_account"
        or payload.get("project_id") != EXPECTED_FIREBASE_PROJECT_ID
        or payload.get("private_key_id") != "ephemeral-demo-key"
        or payload.get("client_email") != "demo-emulator@demo-tutornet.iam.gserviceaccount.com"
        or payload.get("client_id") != "000000000000000000000"
        or payload.get("token_uri") != NON_ROUTABLE_TOKEN_URI
        or payload.get("auth_uri") != NON_ROUTABLE_TOKEN_URI
        or not isinstance(payload.get("private_key"), str)
        or ("BEGIN PRIVATE KEY" not in payload["private_key"] and "BEGIN RSA PRIVATE KEY" not in payload["private_key"])
    ):
        raise StageFailure("ephemeral-sa", "credential-file-policy-mismatch")
    return target


def provision_ephemeral_demo_sa(secrets_dir: Path) -> Path:
    """Generate a new local-only key and store only its scoped emulator credential JSON."""
    try:
        generated = subprocess.run(
            ["openssl", "genpkey", "-algorithm", "RSA", "-pkeyopt", "rsa_keygen_bits:2048"],
            check=False,
            capture_output=True,
            text=True,
        )
    except OSError as exc:
        raise StageFailure("ephemeral-sa", "openssl-key-generation-unavailable") from exc
    if generated.returncode != 0:
        raise StageFailure("ephemeral-sa", "openssl-key-generation-failed")
    return write_ephemeral_demo_sa(secrets_dir, generated.stdout)


def copy_receipt_exclusive(source: Path, target: Path) -> str:
    """Copy one regular receipt without following source/destination symlinks or overwriting."""
    source = Path(source)
    target = Path(target)
    if source.is_symlink():
        raise StageFailure("receipt-preservation", "receipt-source-is-symlink")
    if target.exists() or target.is_symlink():
        raise StageFailure("receipt-preservation", "receipt-destination-exists")
    source_fd = target_fd = -1
    created = False
    completed = False
    try:
        source_fd = os.open(source, os.O_RDONLY | getattr(os, "O_NOFOLLOW", 0))
        source_info = os.fstat(source_fd)
        if not stat.S_ISREG(source_info.st_mode):
            raise StageFailure("receipt-preservation", "receipt-source-not-regular-file")
        target_fd = os.open(
            target,
            os.O_WRONLY | os.O_CREAT | os.O_EXCL | getattr(os, "O_NOFOLLOW", 0),
            0o600,
        )
        created = True
        if os.name == "posix":
            os.fchmod(target_fd, 0o600)
        digest_source = hashlib.sha256()
        while chunk := os.read(source_fd, 64 * 1024):
            digest_source.update(chunk)
            view = memoryview(chunk)
            while view:
                written = os.write(target_fd, view)
                view = view[written:]
        os.fsync(target_fd)
        os.close(target_fd)
        target_fd = -1
        expected = digest_source.hexdigest()
        if sha256_file(target) != expected:
            raise StageFailure("receipt-preservation", "receipt-copy-verification-failed")
        completed = True
        return expected
    except FileExistsError as exc:
        raise StageFailure("receipt-preservation", "receipt-destination-exists") from exc
    except OSError as exc:
        raise StageFailure("receipt-preservation", "receipt-copy-failed") from exc
    finally:
        if source_fd >= 0:
            os.close(source_fd)
        if target_fd >= 0:
            os.close(target_fd)
        if created and not completed and target.exists():
            try:
                target.unlink()
            except OSError:
                pass


def preserve_owned_fixture_receipts(attempt_dir: Path, receipts_dir: Path) -> list[str]:
    """Copy allowlisted receipts to an owned directory using exclusive no-follow creates."""
    if os.name != "posix" or not hasattr(os, "getuid"):
        raise StageFailure("receipt-preservation", "linux-owned-directory-required")
    attempt_dir = Path(attempt_dir)
    receipts_dir = Path(receipts_dir)
    allowed = (
        "firebase-cache-provenance.json",
        "firebase-cache-extraction.json",
        "preflight-receipt.json",
        "launch-receipt.json",
        "runtime-evidence.json",
    )

    def owned_canonical_directory(path: Path, *, private: bool) -> Path:
        if path.is_symlink() or not path.is_dir():
            raise StageFailure("receipt-preservation", "directory-missing-or-symlink")
        try:
            canonical = path.resolve(strict=True)
            info = canonical.stat()
        except OSError as exc:
            raise StageFailure("receipt-preservation", "directory-unavailable") from exc
        if canonical != path.absolute() or info.st_uid != os.getuid():
            raise StageFailure("receipt-preservation", "directory-not-canonical-or-owned")
        if private and info.st_mode & 0o077:
            raise StageFailure("receipt-preservation", "directory-permissions-not-private")
        return canonical

    attempt = owned_canonical_directory(attempt_dir, private=True)
    receipts = owned_canonical_directory(receipts_dir, private=True)
    if not re.fullmatch(r"messaging-e2e-attempt\.[A-Za-z0-9]{8}", attempt.name):
        raise StageFailure("receipt-preservation", "attempt-basename-invalid")
    if attempt.parent == receipts or attempt in receipts.parents or receipts in attempt.parents:
        raise StageFailure("receipt-preservation", "receipt-directory-overlaps-attempt")

    copied: list[str] = []
    for name in allowed:
        source = attempt / name
        if not source.exists() and not source.is_symlink():
            continue
        target = receipts / name
        try:
            source_info = source.lstat()
            if not stat.S_ISREG(source_info.st_mode) or source_info.st_uid != os.getuid():
                raise StageFailure("receipt-preservation", "receipt-source-not-owned-regular-file")
            copy_receipt_exclusive(source, target)
            copied.append(name)
        except StageFailure:
            raise

    required = {"firebase-cache-provenance.json", "firebase-cache-extraction.json"}
    if not required.issubset(copied):
        raise StageFailure("receipt-preservation", "required-cache-receipts-missing")
    return copied


def write_receipt(path: Path, receipt: Mapping[str, Any]) -> None:
    import tempfile

    payload = (json.dumps(receipt, sort_keys=True, indent=2) + "\n").encode("utf-8")
    temp_path: Path | None = None
    fd = -1
    try:
        fd, temp_name = tempfile.mkstemp(prefix=f".{path.name}.", suffix=".tmp", dir=path.parent)
        temp_path = Path(temp_name)
        os.fchmod(fd, 0o600)
        with os.fdopen(fd, "wb", closefd=True) as stream:
            fd = -1
            stream.write(payload)
            stream.flush()
            os.fsync(stream.fileno())
        os.link(temp_path, path, follow_symlinks=False)
    except FileExistsError as exc:
        raise StageFailure("receipt-write", "receipt-destination-exists") from exc
    except OSError as exc:
        raise StageFailure("receipt-write", "exclusive-receipt-publication-failed") from exc
    finally:
        if fd >= 0:
            os.close(fd)
        if temp_path is not None:
            try:
                temp_path.unlink()
            except FileNotFoundError:
                pass


def run_static_checks(repo_root: Path) -> dict[str, Any]:
    compose_path = repo_root / "integration-tests" / "messaging-e2e" / "compose.internal.yaml"
    if not compose_path.is_file():
        raise StageFailure("compose-isolation", "compose-internal-yaml-missing")
    compose_doc = parse_simple_yaml(compose_path.read_text(encoding="utf-8"))
    validate_compose_isolation(compose_doc)
    validate_firebase_config_and_guard(repo_root)
    return {
        "status": "PASS_STATIC_ONLY",
        "e10WritesEnabled": False,
        "composeSha256": sha256_file(compose_path),
        "internalNetwork": EXPECTED_INTERNAL_NETWORK,
    }


def run_preflight(
    repo_root: Path,
    *,
    env: Mapping[str, str] | None = None,
    inspect_image: Callable[[str], Mapping[str, Any] | None] = _default_inspect_image,
    check_linux_host: bool = True,
) -> dict[str, Any]:
    """Run full fail-closed preflight before any container start or Messaging write."""
    source_env = os.environ if env is None else env
    static_result = run_static_checks(repo_root)
    assert_no_ambient_cloud_credentials(source_env)

    if check_linux_host:
        if (
            os.name != "posix"
            or platform.machine().lower() not in ("x86_64", "amd64")
            or not Path("/proc/self/stat").exists()
        ):
            raise StageFailure("host-platform", "linux-x86_64-required")

    run_secrets_dir = source_env.get("RUN_SECRETS_DIR", "")
    if not run_secrets_dir:
        raise StageFailure("ephemeral-sa", "run-secrets-dir-required")
    validate_ephemeral_demo_sa_file(Path(run_secrets_dir))
    jars = check_service_jars(repo_root, env=source_env)
    images = check_offline_images(source_env, inspect_image=inspect_image)
    emulator_image = next((item for item in images if item["source"] == "FIREBASE_EMULATORS_IMAGE"), None)
    if emulator_image is None:
        raise StageFailure("image-provenance", "emulator-image-inspection-missing")
    cache = check_firebase_cache_provenance(
        repo_root,
        source_env,
        expected_image_id=emulator_image["imageId"],
    )
    assert_real_tutor_fixture_available(source_env)
    # No per-attempt synthetic Identity signing/mail key provisioner or
    # verifiable provenance receipt exists in this fixture yet.
    assert_identity_key_provenance_available()
    return {
        "static": static_result,
        "jars": jars,
        "images": images,
        "firebaseCache": cache,
        "e10WritesEnabled": False,
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Messaging E10/E11 isolated fixture preflight")
    parser.add_argument(
        "--mode",
        choices=("static-check", "preflight", "provision-demo-sa", "preserve-receipts"),
        default="preflight",
        help="static-check validates committed files; preflight validates runtime prerequisites; provision-demo-sa creates the synthetic emulator credential",
    )
    parser.add_argument("--secrets-dir", default="", help="Exact private RUN_SECRETS_DIR for synthetic credential provisioning")
    parser.add_argument("--attempt-dir", default="", help="Canonical owned attempt directory for receipt preservation")
    parser.add_argument("--receipts-dir", default="", help="Existing private owned receipt directory")
    parser.add_argument(
        "--repo-root",
        default=str(Path(__file__).resolve().parents[2]),
        help="Repository root directory",
    )
    parser.add_argument("--receipt", default="", help="Optional path for mode-0600 JSON receipt")
    args = parser.parse_args(list(argv) if argv is not None else None)
    repo_root = Path(args.repo_root).resolve()

    try:
        if args.mode == "static-check":
            result = run_static_checks(repo_root)
        elif args.mode == "provision-demo-sa":
            assert_no_ambient_cloud_credentials()
            if os.name != "posix" or not Path("/proc/self/stat").exists():
                raise StageFailure("ephemeral-sa", "linux-host-required")
            if not args.secrets_dir or not os.environ.get("RUN_SECRETS_DIR"):
                raise StageFailure("ephemeral-sa", "run-secrets-dir-required")
            requested_path = Path(args.secrets_dir)
            configured_path = Path(os.environ["RUN_SECRETS_DIR"])
            requested_absolute = Path(os.path.abspath(requested_path))
            configured_absolute = Path(os.path.abspath(configured_path))
            if requested_absolute != configured_absolute:
                raise StageFailure("ephemeral-sa", "run-secrets-dir-mismatch")
            try:
                requested_dir = requested_path.resolve(strict=True)
            except OSError as exc:
                raise StageFailure("ephemeral-sa", "run-secrets-dir-unavailable") from exc
            if requested_path.is_symlink() or requested_dir != requested_absolute:
                raise StageFailure("ephemeral-sa", "secrets-dir-path-mismatch")
            provision_ephemeral_demo_sa(requested_dir)
            print(json.dumps({"status": "SYNTHETIC_DEMO_CREDENTIAL_CREATED", "e10WritesEnabled": False}))
            return 0
        elif args.mode == "preserve-receipts":
            if not args.attempt_dir or not args.receipts_dir:
                raise StageFailure("receipt-preservation", "attempt-and-receipts-dir-required")
            copied = preserve_owned_fixture_receipts(Path(args.attempt_dir), Path(args.receipts_dir))
            print(json.dumps({"status": "RECEIPTS_PRESERVED", "files": copied}, sort_keys=True))
            return 0
        else:
            result = run_preflight(repo_root)
        if args.receipt:
            write_receipt(Path(args.receipt), result)
        print(json.dumps(result, sort_keys=True))
        return 0
    except StageFailure as failure:
        payload = {
            "status": "BLOCKED",
            "stage": failure.stage,
            "code": failure.code,
            "e10WritesEnabled": False,
        }
        if args.receipt:
            write_receipt(Path(args.receipt), payload)
        print(str(failure), file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
