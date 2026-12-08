#!/usr/bin/env python3
"""Offline static and mock unit tests for Messaging E10/E11 isolated fixture preflight."""
from __future__ import annotations

import json
import os
from pathlib import Path
from contextlib import redirect_stdout
from io import StringIO
import tempfile
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import preflight


REPO_ROOT = Path(__file__).resolve().parents[2]
FIREBASE_TOOLS_PACKAGE_INTEGRITY = (
    "sha512-Xo010+PZAj5sL6hn33p19egXDmVlowPZknbs2Rf4nxd6Ulx6gLCd76qHd9XT2lV3B0u7yi0iO0BU5qrLeY8Y+g=="
)
COMPOSE_PATH = REPO_ROOT / "integration-tests" / "messaging-e2e" / "compose.internal.yaml"

VALID_PROC_NET_ROUTE = (
    "Iface\tDestination\tGateway\tFlags\tRefCnt\tUse\tMetric\tMask\tMTU\tWindow\tIRTT\n"
    "eth0\t000012AC\t00000000\t0001\t0\t0\t0\t0000FFFF\t0\t0\t0\n"
)

DEFAULT_ROUTE_PROC_NET_ROUTE = (
    VALID_PROC_NET_ROUTE
    + "eth0\t00000000\t010012AC\t0003\t0\t0\t0\t00000000\t0\t0\t0\n"
)


def _valid_runtime_inputs(project: str = "tn-msg-preflight-test") -> dict:
    net_name = f"{project}_{preflight.EXPECTED_INTERNAL_NETWORK}"
    services = (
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
    compose_doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
    image_admissions = [
        {"source": "E2E_POSTGRES_IMAGE", "reference": "postgres@sha256:" + "a" * 64, "imageId": "sha256:" + "a" * 64, "configUser": "postgres"},
        {"source": "E2E_KAFKA_IMAGE", "reference": "apache/kafka@sha256:" + "b" * 64, "imageId": "sha256:" + "b" * 64, "configUser": "appuser"},
        {"source": "E2E_MAILPIT_IMAGE", "reference": "axllent/mailpit@sha256:" + "c" * 64, "imageId": "sha256:" + "c" * 64, "configUser": "mailpit"},
        {"source": "FIREBASE_EMULATORS_IMAGE", "reference": "sha256:" + "d" * 64, "imageId": "sha256:" + "d" * 64, "configUser": "emulator-image-user"},
        {"source": "pinned-runtime", "reference": preflight.REQUIRED_PINNED_IMAGES[0], "imageId": "sha256:" + "e" * 64, "configUser": "jre-noble-user"},
        {"source": "pinned-runtime", "reference": preflight.REQUIRED_PINNED_IMAGES[1], "imageId": "sha256:" + "f" * 64, "configUser": "jre-alpine-user"},
    ]
    service_admissions = preflight.derive_compose_image_admission(compose_doc, image_admissions)
    containers = {}
    owned_process_receipt = {}
    for idx, svc in enumerate(services, start=1):
        container_id = f"{idx:064x}"
        pid = 1000 + idx
        ticks = f"ticks-{pid}"
        containers[svc] = {
            "Id": container_id,
            "Image": service_admissions[svc]["imageId"],
            "State": {"Running": True, "Pid": pid},
            "Config": {
                "User": service_admissions[svc]["user"],
                "Labels": {
                    "com.docker.compose.project": project,
                    "com.docker.compose.service": svc,
                },
                "Env": [],
            },
            "HostConfig": {
                "PortBindings": {}, "Privileged": False, "CapAdd": [], "Devices": [], "SecurityOpt": [], "GroupAdd": [],
                "ReadonlyRootfs": svc in ("firebase-emulators", "identity-service", "marketplace-service", "messaging-service"),
                "Tmpfs": {
                    path: "rw,nosuid,nodev,uid=65532,gid=65532,mode=0700"
                    for path in preflight.EXPECTED_TMPFS_PATHS[svc]
                },
            },
            "NetworkSettings": {
                "Ports": {"8080/tcp": None},
                "Networks": {net_name: {"IPAddress": f"172.18.0.{idx + 1}"}},
            },
            "Mounts": [],
        }
        owned_process_receipt[svc] = {"containerId": container_id, "pid": pid, "startTicks": ticks}
    volume_mounts = {
        "identity-postgres": "identity-pg",
        "marketplace-postgres": "marketplace-pg",
        "messaging-postgres": "messaging-pg",
        "kafka": "kafka",
    }
    for service, suffix in volume_mounts.items():
        destination = "/var/lib/postgresql/data" if service.endswith("postgres") else "/tmp/kraft-combined-logs"
        volume_name = f"{project}_messaging-e2e-{suffix}"
        containers[service]["Mounts"] = [{
            "Type": "volume", "Name": volume_name,
            "Source": f"/var/lib/docker/volumes/{volume_name}/_data",
            "Destination": destination, "RW": True,
        }]
    volume_inspects = {}
    for service, suffix in volume_mounts.items():
        name = f"{project}_messaging-e2e-{suffix}"
        logical_name = f"messaging-e2e-{suffix}"
        mountpoint = f"/var/lib/docker/volumes/{name}/_data"
        volume_inspects[name] = {
            "Name": name, "Driver": "local", "Scope": "local", "Options": None,
            "Mountpoint": mountpoint,
            "Labels": {
                "com.docker.compose.project": project,
                "com.docker.compose.volume": logical_name,
            },
        }
    containers["identity-service"]["Mounts"] = [
        {"Type": "bind", "Source": "/run/fixture/identity.jar", "Destination": "/app/app.jar", "RW": False}
    ]
    containers["marketplace-service"]["Mounts"] = [
        {"Type": "bind", "Source": "/run/fixture/marketplace.jar", "Destination": "/app/app.jar", "RW": False}
    ]
    containers["messaging-service"]["Mounts"] = [
        {"Type": "bind", "Source": "/run/fixture/messaging.jar", "Destination": "/app/app.jar", "RW": False},
        {"Type": "bind", "Source": "/run/fixture/demo-firebase-sa.json", "Destination": preflight.EXPECTED_SA_MOUNT_PATH, "RW": False},
    ]
    return {
        "project_name": project,
        "compose_doc": compose_doc,
        "image_admissions": image_admissions,
        "network_inspect": {
            "Name": net_name,
            "Internal": True,
            "Labels": {
                "com.docker.compose.project": project,
                "com.docker.compose.network": preflight.EXPECTED_INTERNAL_NETWORK,
            },
        },
        "container_inspects": containers,
        "volume_inspects": volume_inspects,
        "owned_process_receipt": owned_process_receipt,
        "messaging_environ": dict(preflight.EXPECTED_MESSAGING_ENV),
        "messaging_routes": [{"dst": "172.18.0.0/16", "dev": "eth0", "scope": "link"}],
        "messaging_proc_net_route": VALID_PROC_NET_ROUTE,
        "egress_probe_results": {
            "imds": "ENETUNREACH",
            "public-ip": "ENETUNREACH",
            "cloud-firestore": "EAI_AGAIN",
        },
        "endpoint_statuses": {
            "auth_emulator": 200,
            "firestore_emulator": 200,
            "identity_jwks": 200,
            "marketplace_readiness": 200,
            "messaging_readiness": 200,
            "messaging_unauth_conversations": 401,
            "firestore_conversations_list": 200,
        },
        "messaging_logs": '{"level":"INFO","message":"Started MessagingServiceApplication"}\n',
        "messaging_process_proof": {
            "pid": 1009,
            "startTicks": "ticks-1009",
            "commandLine": "java -Djava.awt.headless=true -jar /app/app.jar",
            "jarSha256": "e" * 64,
        },
        "expected_messaging_jar_sha256": "e" * 64,
        "expected_messaging_mount_sources": {
            "/app/app.jar": "/run/fixture/messaging.jar",
            preflight.EXPECTED_SA_MOUNT_PATH: "/run/fixture/demo-firebase-sa.json",
        },
        "expected_service_mount_sources": {
            "identity-postgres": {"/var/lib/postgresql/data": "messaging-e2e-identity-pg"},
            "marketplace-postgres": {"/var/lib/postgresql/data": "messaging-e2e-marketplace-pg"},
            "messaging-postgres": {"/var/lib/postgresql/data": "messaging-e2e-messaging-pg"},
            "kafka": {"/tmp/kraft-combined-logs": "messaging-e2e-kafka"},
            "identity-service": {"/app/app.jar": "/run/fixture/identity.jar"},
            "marketplace-service": {"/app/app.jar": "/run/fixture/marketplace.jar"},
            "messaging-service": {
                "/app/app.jar": "/run/fixture/messaging.jar",
                preflight.EXPECTED_SA_MOUNT_PATH: "/run/fixture/demo-firebase-sa.json",
            },
        },
        "read_start_ticks": lambda pid: f"ticks-{pid}",
    }


class StaticComposeAndGuardTests(unittest.TestCase):
    def test_compose_volume_definitions_reject_host_bind_driver_options(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["volumes"]["messaging-e2e-identity-pg"] = {
            "driver": "local",
            "driver_opts": {"type": "none", "o": "bind", "device": "/host/data"},
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "compose-nondefault-volume-definition")

    def test_compose_volume_definitions_reject_unapproved_external_or_driver(self) -> None:
        for definition in ({"external": True}, {"driver": "nfs"}):
            doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
            doc["volumes"]["messaging-e2e-kafka"] = definition
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.validate_compose_isolation(doc)
            self.assertEqual(ctx.exception.code, "compose-nondefault-volume-definition")

    def test_compose_rejects_group_and_security_profile_overrides(self) -> None:
        for key, value in (("group_add", ["0"]), ("security_opt", ["seccomp=unconfined"])):
            doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
            doc["services"]["identity-service"][key] = value
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.validate_compose_isolation(doc)
            self.assertEqual(ctx.exception.code, f"host-control-forbidden-identity-service-{key}")

    def test_runbook_cleanup_requires_owned_canonical_child_and_preserves_receipts(self) -> None:
        readme = (REPO_ROOT / "integration-tests" / "messaging-e2e" / "README.md").read_text(encoding="utf-8")
        cleanup = readme.split("### Owned Attempt Cleanup", 1)[1]
        self.assertIn('test ! -L "$E2E_ATTEMPT_DIR"', cleanup)
        self.assertIn('test "$(dirname -- "$canonical_attempt")" = "$canonical_parent"', cleanup)
        self.assertIn(r"^messaging-e2e-attempt\.[A-Za-z0-9]{8}$", cleanup)
        self.assertIn("firebase-cache-provenance.json", cleanup)
        self.assertIn("firebase-cache-extraction.json", cleanup)
        self.assertIn("--mode preserve-receipts", cleanup)
        self.assertNotIn("cp -- \"$source\"", cleanup)
        self.assertIn('if [[ "$receipts_dir" == "$canonical_attempt" ||', cleanup)
        self.assertIn('"$receipts_dir" == "${canonical_attempt%/}/"*', cleanup)
        self.assertIn('"$canonical_attempt" == "${receipts_dir%/}/"*', cleanup)
        self.assertIn("rm -rf -- \"$canonical_attempt\"", cleanup)

    def test_receipt_copy_is_exclusive_and_preserves_existing_destination(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root / "source.json"
            target = root / "target.json"
            source.write_text("receipt bytes", encoding="utf-8")
            expected = preflight.sha256_file(source)
            self.assertEqual(preflight.copy_receipt_exclusive(source, target), expected)
            self.assertEqual(target.read_text(encoding="utf-8"), "receipt bytes")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.copy_receipt_exclusive(source, target)
            self.assertEqual(ctx.exception.code, "receipt-destination-exists")
            self.assertEqual(target.read_text(encoding="utf-8"), "receipt bytes")

    def test_receipt_copy_rejects_dangling_destination_symlink(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root / "source.json"
            target = root / "target.json"
            source.write_text("receipt bytes", encoding="utf-8")
            try:
                target.symlink_to(root / "missing-target.json")
            except (OSError, NotImplementedError):
                self.skipTest("symlink creation is unavailable on this host")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.copy_receipt_exclusive(source, target)
            self.assertEqual(ctx.exception.stage, "receipt-preservation")
            self.assertEqual(ctx.exception.code, "receipt-destination-exists")
            self.assertTrue(target.is_symlink())

    def test_receipt_write_uses_exclusive_temp_and_never_follows_destination_symlink(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            target = root / "receipt.json"
            sentinel = root / "sentinel.txt"
            sentinel.write_text("preserve", encoding="utf-8")
            (root / "receipt.json.tmp").symlink_to(sentinel)
            target.symlink_to(sentinel)
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.write_receipt(target, {"status": "test"})
            self.assertEqual(ctx.exception.code, "receipt-destination-exists")
            self.assertEqual(sentinel.read_text(encoding="utf-8"), "preserve")
            self.assertTrue(target.is_symlink())

    def test_receipt_write_refuses_existing_regular_file(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / "receipt.json"
            target.write_text("keep", encoding="utf-8")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.write_receipt(target, {"status": "test"})
            self.assertEqual(ctx.exception.code, "receipt-destination-exists")
            self.assertEqual(target.read_text(encoding="utf-8"), "keep")

    def test_committed_fixture_passes_static_checks(self) -> None:
        result = preflight.run_static_checks(REPO_ROOT)
        self.assertEqual(result["status"], "PASS_STATIC_ONLY")
        self.assertFalse(result["e10WritesEnabled"])
        self.assertEqual(result["internalNetwork"], preflight.EXPECTED_INTERNAL_NETWORK)

    def test_compose_rejects_non_internal_network(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["networks"][preflight.EXPECTED_INTERNAL_NETWORK]["internal"] = False
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "network-must-set-internal-true")

    def test_compose_rejects_missing_service_network_attachment(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        del doc["services"]["identity-postgres"]["networks"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "service-network-attachment-mismatch-identity-postgres")

    def test_compose_rejects_extra_service_network_attachment(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["identity-postgres"]["networks"] = [preflight.EXPECTED_INTERNAL_NETWORK, "bridge"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "service-network-attachment-mismatch-identity-postgres")

    def test_compose_rejects_second_network(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["networks"]["egress_net"] = {"internal": False}
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "must-define-single-internal-network")

    def test_compose_rejects_host_published_ports(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["messaging-service"]["ports"] = ["127.0.0.1:8080:8080"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "host-ports-forbidden-messaging-service")

    def test_compose_rejects_network_mode_or_extra_hosts(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["firebase-emulators"]["network_mode"] = "host"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "network-mode-forbidden-firebase-emulators")

        doc2 = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc2["services"]["messaging-service"]["extra_hosts"] = ["firestore.googleapis.com:127.0.0.1"]
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.validate_compose_isolation(doc2)
        self.assertEqual(ctx2.exception.code, "extra-hosts-forbidden-messaging-service")

    def test_compose_rejects_adc_env_or_weakened_messaging_security(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["messaging-service"]["environment"]["GOOGLE_APPLICATION_CREDENTIALS"] = "/tmp/adc.json"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "forbidden-messaging-env-GOOGLE_APPLICATION_CREDENTIALS")

        doc2 = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc2["services"]["messaging-service"]["environment"]["SECURITY_MODE"] = "PERMIT_ALL"
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.validate_compose_isolation(doc2)
        self.assertEqual(ctx2.exception.code, "messaging-env-mismatch-SECURITY_MODE")

    def test_compose_requires_digest_or_admitted_image_reference(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["mailpit"]["image"] = "axllent/mailpit:latest"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.stage, "image-provenance")

    def test_compose_rejects_cloud_credentials_on_every_service(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["identity-service"]["environment"]["GOOGLE_APPLICATION_CREDENTIALS"] = "/tmp/adc.json"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "forbidden-env-identity-service-GOOGLE_APPLICATION_CREDENTIALS")

    def test_compose_rejects_unapproved_bind_and_host_privilege_controls(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["identity-postgres"]["volumes"].append("/var/run/docker.sock:/host/docker.sock")
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "compose-mount-set-mismatch-identity-postgres")

        doc2 = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc2["services"]["mailpit"]["devices"] = ["/dev/fuse:/dev/fuse"]
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.validate_compose_isolation(doc2)
        self.assertEqual(ctx2.exception.code, "host-control-forbidden-mailpit-devices")

    def test_compose_rejects_extra_tmpfs_path(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["identity-service"]["tmpfs"].append("/run/extra:rw")
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "compose-tmpfs-set-mismatch-identity-service")

    def test_compose_rejects_writable_service_root(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["identity-service"]["read_only"] = False
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "read-only-root-required-identity-service")

    def test_compose_requires_writable_emulator_cache_paths_and_direct_cli(self) -> None:
        dockerfile = (REPO_ROOT / "integration-tests" / "messaging-e2e" / "firebase-emulators.Dockerfile").read_text(encoding="utf-8")
        preflight.validate_emulator_dockerfile(dockerfile)
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_emulator_dockerfile(dockerfile.replace("HOME=/var/run/firebase-config", "HOME=/root"))
        self.assertEqual(ctx.exception.stage, "firebase-build")

    def test_compose_rejects_missing_emulator_tmpfs_mount(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        doc["services"]["firebase-emulators"]["tmpfs"] = ["/tmp:rw,uid=65532,gid=65532"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "emulator-writable-tmpfs-missing-/var/run/firebase-work")

    def test_compose_rejects_missing_messaging_emulator_dependency(self) -> None:
        doc = preflight.parse_simple_yaml(COMPOSE_PATH.read_text(encoding="utf-8"))
        del doc["services"]["messaging-service"]["depends_on"]["firebase-emulators"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_compose_isolation(doc)
        self.assertEqual(ctx.exception.code, "messaging-must-wait-healthy-firebase-emulators")

    def test_ambient_cloud_credentials_blocked_without_echoing_values(self) -> None:
        sentinel = "super-secret-do-not-print"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.assert_no_ambient_cloud_credentials(
                {"GOOGLE_APPLICATION_CREDENTIALS": sentinel, "AWS_ACCESS_KEY_ID": sentinel}
            )
        self.assertEqual(ctx.exception.stage, "credential-boundary")
        self.assertNotIn(sentinel, str(ctx.exception))
        self.assertIn("GOOGLE_APPLICATION_CREDENTIALS", ctx.exception.code)


class DeterministicPrerequisiteBlockerTests(unittest.TestCase):
    def test_image_inspect_adapter_rejects_missing_or_invalid_config_user(self) -> None:
        base = {"Id": "sha256:" + "a" * 64, "RepoDigests": []}
        malformed_configs = (
            None,
            {"Config": None},
            {"Config": "invalid"},
            {"Config": {}},
            {"Config": {"User": None}},
            {"Config": {"User": 1000}},
        )
        for override in malformed_configs:
            payload = dict(base)
            if override is not None:
                payload.update(override)
            with self.subTest(config=override), patch(
                "preflight.subprocess.run",
                return_value=SimpleNamespace(returncode=0, stdout=json.dumps(payload)),
            ):
                with self.assertRaises(preflight.StageFailure) as ctx:
                    preflight._default_inspect_image("postgres@sha256:" + "b" * 64)
                self.assertEqual(ctx.exception.code, "image-config-user-unknown")

    def test_image_inspect_adapter_accepts_present_empty_default_user(self) -> None:
        payload = {"Id": "sha256:" + "a" * 64, "RepoDigests": [], "Config": {"User": ""}}
        with patch(
            "preflight.subprocess.run",
            return_value=SimpleNamespace(returncode=0, stdout=json.dumps(payload)),
        ):
            inspected = preflight._default_inspect_image("postgres@sha256:" + "b" * 64)
        self.assertEqual(inspected["configUser"], "")

    def test_identity_key_provenance_unavailable_fails_closed(self) -> None:
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.assert_identity_key_provenance_available()
        self.assertEqual(ctx.exception.stage, "identity-fixture")
        self.assertEqual(ctx.exception.code, "synthetic-signing-mail-provenance-unavailable")

    def test_full_preflight_blocks_missing_synthetic_credential_mount(self) -> None:
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.run_preflight(REPO_ROOT, env={}, check_linux_host=False)
        self.assertEqual(ctx.exception.stage, "ephemeral-sa")
        self.assertEqual(ctx.exception.code, "run-secrets-dir-required")

    def test_full_preflight_blocks_when_compose_credential_file_is_absent(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.run_preflight(
                    REPO_ROOT,
                    env={"RUN_SECRETS_DIR": str(secrets_dir)},
                    check_linux_host=False,
                )
            self.assertEqual(ctx.exception.stage, "ephemeral-sa")
            self.assertEqual(ctx.exception.code, "credential-file-missing-or-unsafe")

    def test_missing_service_jars_block_deterministically(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.check_service_jars(root)
            self.assertEqual(ctx.exception.stage, "missing-jar")
            self.assertEqual(ctx.exception.code, "identity-service")

    def test_ambiguous_service_jars_block_deterministically(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for svc in preflight.REQUIRED_SERVICE_JARS:
                target = root / "services" / svc / "target"
                target.mkdir(parents=True)
                (target / f"{svc}-0.1.0-SNAPSHOT.jar").write_bytes(b"jar-bytes")
            (root / "services" / "messaging-service" / "target" / "messaging-service-0.2.0.jar").write_bytes(b"dup")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.check_service_jars(root)
            self.assertEqual(ctx.exception.stage, "missing-jar")
            self.assertEqual(ctx.exception.code, "messaging-service-expected-1-found-2")

    def test_missing_offline_image_blocks_deterministically(self) -> None:
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.check_offline_images({}, inspect_image=lambda _: {"imageId": "sha256:" + "a" * 64})
        self.assertEqual(ctx.exception.stage, "image-provenance")
        self.assertIn("e2e_postgres_image", ctx.exception.code)

        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.check_offline_images(
                {
                    "E2E_POSTGRES_IMAGE": "postgres@sha256:" + "a" * 64,
                    "E2E_KAFKA_IMAGE": "apache/kafka@sha256:" + "b" * 64,
                    "E2E_MAILPIT_IMAGE": "axllent/mailpit@sha256:" + "c" * 64,
                    "FIREBASE_EMULATORS_IMAGE": "sha256:" + "d" * 64,
                },
                inspect_image=lambda ref: None if "kafka" in ref else {"imageId": "sha256:" + "a" * 64, "repoDigests": [ref], "configUser": "fixture-user"},
            )
        self.assertEqual(ctx2.exception.stage, "missing-image")
        self.assertIn("e2e_kafka_image", ctx2.exception.code)

    def test_mutable_or_unknown_image_digest_blocks_even_if_image_exists(self) -> None:
        refs = {
            "E2E_POSTGRES_IMAGE": "postgres:17-alpine",
            "E2E_KAFKA_IMAGE": "apache/kafka:4.1.0",
            "E2E_MAILPIT_IMAGE": "axllent/mailpit:v1.27.0",
            "FIREBASE_EMULATORS_IMAGE": "tutornet/firebase-emulators:offline",
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.check_offline_images(refs, inspect_image=lambda _: {"imageId": "sha256:present", "repoDigests": []})
        self.assertEqual(ctx.exception.stage, "image-provenance")

    def test_immutable_image_must_match_inspected_digest(self) -> None:
        digest = "a" * 64
        ref = f"postgres@sha256:{digest}"
        refs = {
            "E2E_POSTGRES_IMAGE": ref,
            "E2E_KAFKA_IMAGE": f"apache/kafka@sha256:{'b' * 64}",
            "E2E_MAILPIT_IMAGE": f"axllent/mailpit@sha256:{'c' * 64}",
            "FIREBASE_EMULATORS_IMAGE": f"tutornet/firebase-emulators@sha256:{'d' * 64}",
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.check_offline_images(
                refs,
                inspect_image=lambda image: {"imageId": "sha256:present", "repoDigests": ["postgres@sha256:" + "e" * 64], "configUser": "fixture-user"},
            )
        self.assertEqual(ctx.exception.stage, "image-provenance")

    def test_image_admission_receipt_captures_inspected_config_user(self) -> None:
        refs = {
            "E2E_POSTGRES_IMAGE": "postgres@sha256:" + "a" * 64,
            "E2E_KAFKA_IMAGE": "apache/kafka@sha256:" + "b" * 64,
            "E2E_MAILPIT_IMAGE": "axllent/mailpit@sha256:" + "c" * 64,
            "FIREBASE_EMULATORS_IMAGE": "sha256:" + "d" * 64,
        }
        receipts = preflight.check_offline_images(
            refs,
            inspect_image=lambda image: {
                "imageId": image if image.startswith("sha256:") else "sha256:" + "e" * 64,
                "repoDigests": [image], "configUser": "pinned-image-user",
            },
        )
        self.assertTrue(all(receipt["configUser"] == "pinned-image-user" for receipt in receipts))

    def test_image_admission_fails_closed_when_config_user_is_unavailable(self) -> None:
        refs = {
            "E2E_POSTGRES_IMAGE": "postgres@sha256:" + "a" * 64,
            "E2E_KAFKA_IMAGE": "apache/kafka@sha256:" + "b" * 64,
            "E2E_MAILPIT_IMAGE": "axllent/mailpit@sha256:" + "c" * 64,
            "FIREBASE_EMULATORS_IMAGE": "sha256:" + "d" * 64,
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.check_offline_images(
                refs,
                inspect_image=lambda image: {
                    "imageId": image if image.startswith("sha256:") else "sha256:" + "e" * 64,
                    "repoDigests": [image],
                },
            )
        self.assertEqual(ctx.exception.code, "pinned-runtime-config-user-unknown")

    def test_firebase_cache_requires_matching_lock_and_reviewed_jar_digest(self) -> None:
        jar_digest = "a" * 64
        lock_digest = "b" * 64
        base = {
            "projectId": "demo-tutornet",
            "firebaseToolsVersion": preflight.EXPECTED_FIREBASE_TOOLS_VERSION,
            "firebaseToolsPackageIntegrity": FIREBASE_TOOLS_PACKAGE_INTEGRITY,
            "packageLockSha256": lock_digest,
            "emulatorJarSha256": jar_digest,
        }
        manifest = {
            "files": {
                "provenanceSha256": "c" * 64,
                "emulatorJarSha256": jar_digest,
            }
        }
        with self.assertRaises(preflight.StageFailure) as unknown:
            preflight.validate_firebase_cache_provenance(
                base,
                lockfile_sha256=lock_digest,
                expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                expected_emulator_jar_sha256="",
                actual_emulator_jar_sha256=jar_digest,
                actual_provenance_file_sha256="c" * 64,
                expected_image_id="sha256:" + "d" * 64,
                extracted_from_image_id="sha256:" + "d" * 64,
                extraction_manifest=manifest,
            )
        self.assertEqual(unknown.exception.code, "expected-emulator-jar-digest-unknown")

        with self.assertRaises(preflight.StageFailure) as mismatch:
            preflight.validate_firebase_cache_provenance(
                base,
                lockfile_sha256="c" * 64,
                expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                expected_emulator_jar_sha256=jar_digest,
                actual_emulator_jar_sha256=jar_digest,
                actual_provenance_file_sha256="c" * 64,
                expected_image_id="sha256:" + "d" * 64,
                extracted_from_image_id="sha256:" + "d" * 64,
                extraction_manifest=manifest,
            )
        self.assertEqual(mismatch.exception.code, "lockfile-digest-mismatch")

        preflight.validate_firebase_cache_provenance(
            base,
            lockfile_sha256=lock_digest,
            expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
            expected_emulator_jar_sha256=jar_digest,
            actual_emulator_jar_sha256=jar_digest,
            actual_provenance_file_sha256="c" * 64,
            expected_image_id="sha256:" + "d" * 64,
            extracted_from_image_id="sha256:" + "d" * 64,
            extraction_manifest=manifest,
        )

    def test_firebase_cache_rejects_unknown_auth_cli_package_integrity(self) -> None:
        provenance = {
            "projectId": preflight.EXPECTED_FIREBASE_PROJECT_ID,
            "firebaseToolsVersion": preflight.EXPECTED_FIREBASE_TOOLS_VERSION,
            "packageLockSha256": "b" * 64,
            "emulatorJarSha256": "a" * 64,
            "firebaseToolsPackageIntegrity": "unknown",
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_firebase_cache_provenance(
                provenance,
                lockfile_sha256="b" * 64,
                expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                expected_emulator_jar_sha256="a" * 64,
                actual_emulator_jar_sha256="a" * 64,
                actual_provenance_file_sha256="c" * 64,
                expected_image_id="sha256:" + "d" * 64,
                extracted_from_image_id="sha256:" + "d" * 64,
                extraction_manifest={
                    "files": {"provenanceSha256": "c" * 64, "emulatorJarSha256": "a" * 64}
                },
            )
        self.assertEqual(ctx.exception.code, "cached-firebase-tools-package-integrity-unknown")

        provenance["firebaseToolsPackageIntegrity"] = "sha512-" + "A" * 86 + "=="
        with self.assertRaises(preflight.StageFailure) as mismatch:
            preflight.validate_firebase_cache_provenance(
                provenance,
                lockfile_sha256="b" * 64,
                expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                expected_emulator_jar_sha256="a" * 64,
                actual_emulator_jar_sha256="a" * 64,
                actual_provenance_file_sha256="c" * 64,
                expected_image_id="sha256:" + "d" * 64,
                extracted_from_image_id="sha256:" + "d" * 64,
                extraction_manifest={
                    "files": {"provenanceSha256": "c" * 64, "emulatorJarSha256": "a" * 64}
                },
            )
        self.assertEqual(mismatch.exception.code, "firebase-tools-package-integrity-mismatch")

    def test_emulator_image_guard_requires_auth_and_firestore_staging(self) -> None:
        dockerfile = (
            REPO_ROOT / "integration-tests" / "messaging-e2e" / "firebase-emulators.Dockerfile"
        ).read_text(encoding="utf-8")
        auth_stage = (
            'node /app/node_modules/firebase-tools/lib/bin/firebase.js '
            'emulators:exec --only auth,firestore --project demo-tutornet '
            '--config /app/firebase.internal.json "true"'
        )
        preflight.validate_emulator_dockerfile(dockerfile)
        without_auth_stage = dockerfile.replace(auth_stage, "", 1)
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_emulator_dockerfile(without_auth_stage)
        self.assertEqual(
            ctx.exception.code,
            "dockerfile-missing-token(emulators:exec --only auth,firestore --project demo-tutornet)",
        )

    def test_firebase_cache_extraction_must_match_exact_runtime_image(self) -> None:
        jar_digest = "a" * 64
        lock_digest = "b" * 64
        image_id = "sha256:" + "d" * 64
        provenance = {
            "projectId": "demo-tutornet",
            "firebaseToolsVersion": preflight.EXPECTED_FIREBASE_TOOLS_VERSION,
            "firebaseToolsPackageIntegrity": FIREBASE_TOOLS_PACKAGE_INTEGRITY,
            "packageLockSha256": lock_digest,
            "emulatorJarSha256": jar_digest,
        }
        manifest = {
            "sourceImageId": image_id,
            "files": {
                "provenanceSha256": "c" * 64,
                "emulatorJarSha256": jar_digest,
            },
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.validate_firebase_cache_provenance(
                provenance,
                lockfile_sha256=lock_digest,
                expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                expected_emulator_jar_sha256=jar_digest,
                actual_emulator_jar_sha256=jar_digest,
                actual_provenance_file_sha256="c" * 64,
                expected_image_id=image_id,
                extracted_from_image_id="sha256:" + "e" * 64,
                extraction_manifest=manifest,
            )
        self.assertEqual(ctx.exception.code, "cache-extraction-image-mismatch")

    def test_firebase_cache_rejects_mixed_extraction_files(self) -> None:
        jar_digest = "a" * 64
        image_id = "sha256:" + "d" * 64
        provenance = {
            "projectId": preflight.EXPECTED_FIREBASE_PROJECT_ID,
            "firebaseToolsVersion": preflight.EXPECTED_FIREBASE_TOOLS_VERSION,
            "firebaseToolsPackageIntegrity": FIREBASE_TOOLS_PACKAGE_INTEGRITY,
            "packageLockSha256": "b" * 64,
            "emulatorJarSha256": jar_digest,
        }
        for file_digests, actual_provenance_digest, actual_jar_digest, expected_code in (
            ({"provenanceSha256": "e" * 64, "emulatorJarSha256": jar_digest}, "f" * 64, jar_digest,
             "cache-extraction-provenanceSha256-mismatch"),
            ({"provenanceSha256": "f" * 64, "emulatorJarSha256": "e" * 64}, "f" * 64, jar_digest,
             "cache-extraction-emulatorJarSha256-mismatch"),
        ):
            with self.subTest(expected_code=expected_code):
                with self.assertRaises(preflight.StageFailure) as ctx:
                    preflight.validate_firebase_cache_provenance(
                        provenance,
                        lockfile_sha256="b" * 64,
                        expected_firebase_tools_package_integrity=FIREBASE_TOOLS_PACKAGE_INTEGRITY,
                        expected_emulator_jar_sha256=jar_digest,
                        actual_emulator_jar_sha256=actual_jar_digest,
                        actual_provenance_file_sha256=actual_provenance_digest,
                        expected_image_id=image_id,
                        extracted_from_image_id=image_id,
                        extraction_manifest={"sourceImageId": image_id, "files": file_digests},
                    )
                self.assertEqual(ctx.exception.code, expected_code)

    def test_real_tutor_fixture_absence_blocks_even_when_jars_and_images_exist(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            # Copy static test-only fixture files into temp repo root
            for rel in (
                "integration-tests/messaging-e2e/compose.internal.yaml",
                "integration-tests/messaging-e2e/firebase.internal.json",
                "integration-tests/messaging-e2e/firebase-emulators.Dockerfile",
                "services/messaging-service/firebase/package-lock.json",
                "services/messaging-service/firebase/scripts/local-upstream-emulator-guard.js",
            ):
                dst = root / rel
                dst.parent.mkdir(parents=True, exist_ok=True)
                dst.write_bytes((REPO_ROOT / rel).read_bytes())
            for svc in preflight.REQUIRED_SERVICE_JARS:
                target = root / "services" / svc / "target"
                target.mkdir(parents=True, exist_ok=True)
                (target / f"{svc}-0.1.0-SNAPSHOT.jar").write_bytes(b"jar-bytes")
            cache_dir = root / "cache-provenance"
            cache_dir.mkdir()
            emulator_jar = cache_dir / "cloud-firestore-emulator.jar"
            emulator_jar.write_bytes(b"emulator-cache")
            lockfile = root / "services" / "messaging-service" / "firebase" / "package-lock.json"
            jar_digest = preflight.sha256_file(emulator_jar)
            lock_data = json.loads(lockfile.read_text(encoding="utf-8"))
            firebase_tools_package_integrity = lock_data["packages"]["node_modules/firebase-tools"]["integrity"]
            (cache_dir / "provenance.json").write_text(
                json.dumps({
                    "projectId": preflight.EXPECTED_FIREBASE_PROJECT_ID,
                    "firebaseToolsVersion": preflight.EXPECTED_FIREBASE_TOOLS_VERSION,
                    "firebaseToolsPackageIntegrity": firebase_tools_package_integrity,
                    "packageLockSha256": preflight.sha256_file(lockfile),
                    "emulatorJarSha256": jar_digest,
                }),
                encoding="utf-8",
            )
            (cache_dir / "extraction-receipt.json").write_text(
                json.dumps({
                    "sourceImageId": "sha256:" + "d" * 64,
                    "files": {
                        "provenanceSha256": preflight.sha256_file(cache_dir / "provenance.json"),
                        "emulatorJarSha256": jar_digest,
                    },
                }),
                encoding="utf-8",
            )
            env = {
                "E2E_POSTGRES_IMAGE": "postgres@sha256:" + "a" * 64,
                "E2E_KAFKA_IMAGE": "apache/kafka@sha256:" + "b" * 64,
                "E2E_MAILPIT_IMAGE": "axllent/mailpit@sha256:" + "c" * 64,
                "FIREBASE_EMULATORS_IMAGE": "sha256:" + "d" * 64,
                "E2E_FIREBASE_CACHE_PROVENANCE_FILE": str(cache_dir / "provenance.json"),
                "E2E_FIREBASE_CACHE_EXTRACTION_RECEIPT_FILE": str(cache_dir / "extraction-receipt.json"),
                "E2E_FIREBASE_EMULATOR_JAR": str(emulator_jar),
                "E2E_FIREBASE_EMULATOR_JAR_SHA256": jar_digest,
            }
            secrets_dir = root / "run-secrets"
            secrets_dir.mkdir(mode=0o700)
            preflight.write_ephemeral_demo_sa(
                secrets_dir,
                "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n",
            )
            env["RUN_SECRETS_DIR"] = str(secrets_dir)
            for service in preflight.REQUIRED_SERVICE_JARS:
                jar_path = next((root / "services" / service / "target").glob(f"{service}-*.jar"))
                env[f"E2E_{service.replace('-', '_').upper()}_JAR_SHA256"] = preflight.sha256_file(jar_path)
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.run_preflight(
                    root,
                    env=env,
                    inspect_image=lambda ref: {
                        "imageId": ref if ref.startswith("sha256:") else "sha256:" + "a" * 64,
                        "repoDigests": [ref],
                        "configUser": "fixture-image-user",
                    },
                    check_linux_host=False,
                )
            self.assertEqual(ctx.exception.stage, "real-tutor-eligibility-fixture-missing")

    def test_built_service_jar_requires_reviewed_digest(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for service in preflight.REQUIRED_SERVICE_JARS:
                target = root / "services" / service / "target"
                target.mkdir(parents=True)
                (target / f"{service}-0.1.0-SNAPSHOT.jar").write_bytes(b"candidate-jar")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.check_service_jars(root, env={})
        self.assertEqual(ctx.exception.stage, "artifact-provenance")
        self.assertEqual(ctx.exception.code, "e2e_identity_service_jar_sha256-digest-unknown")


class MockRuntimeIsolationAndOwnershipTests(unittest.TestCase):
    def test_valid_isolated_runtime_passes_pre_write_verification(self) -> None:
        inputs = _valid_runtime_inputs()
        result = preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertTrue(result["networkInternal"])
        self.assertTrue(result["egressBlocked"])
        self.assertEqual(result["ownership"]["messaging-service"]["startTicks"], "ticks-1009")

    def test_non_internal_docker_network_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["network_inspect"]["Internal"] = False
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "docker-network-not-internal")

    def test_process_must_match_harness_launch_receipt(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["owned_process_receipt"]["messaging-service"]["containerId"] = "wrong-container"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "process-identity-does-not-match-launch-messaging-service")

    def test_emulator_must_have_no_host_mounts(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["firebase-emulators"]["Mounts"] = [
            {"Type": "bind", "Source": "/host/cache", "Destination": "/opt/firebase-cache", "RW": False}
        ]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "runtime-mount-set-mismatch-firebase-emulators")

    def test_unapproved_host_bind_on_database_service_fails_runtime_mount_allowlist(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-postgres"]["Mounts"] = [{
            "Type": "bind", "Source": "/var/run/docker.sock", "Destination": "/var/lib/postgresql/data", "RW": True,
        }]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "named-volume-required-identity-postgres-/var/lib/postgresql/data")

    def test_runtime_rejects_host_privilege_escape(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-service"]["HostConfig"]["Privileged"] = True
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "unsafe-container-privilege-identity-service")

    def test_runtime_rejects_unapproved_tmpfs_path(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-service"]["HostConfig"]["Tmpfs"]["/host"] = "rw"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "runtime-tmpfs-set-mismatch-identity-service")

    def test_runtime_user_must_match_admitted_image_and_compose_value(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-service"]["Config"]["User"] = "0:0"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "container-user-mismatch-identity-service")

    def test_forged_matching_caller_user_map_is_not_accepted(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-service"]["Config"]["User"] = "0:0"
        forged_users = {service: info["Config"]["User"] for service, info in inputs["container_inspects"].items()}
        with self.assertRaises(TypeError):
            preflight.verify_running_isolation_and_ownership(**inputs, expected_container_users=forged_users)
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "container-user-mismatch-identity-service")

    def test_default_user_is_derived_from_admitted_immutable_image(self) -> None:
        inputs = _valid_runtime_inputs()
        # postgres has no Compose user override, so the immutable image receipt supplies it.
        result = preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(result["ownership"]["identity-postgres"]["image"], "sha256:" + "a" * 64)

    def test_runtime_rejects_security_opt_or_group_add_override(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["identity-service"]["HostConfig"]["SecurityOpt"] = ["seccomp=unconfined"]
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "unsafe-container-security-override-identity-service")

        inputs2 = _valid_runtime_inputs()
        inputs2["container_inspects"]["messaging-service"]["HostConfig"]["GroupAdd"] = ["0"]
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.verify_running_isolation_and_ownership(**inputs2)
        self.assertEqual(ctx2.exception.code, "unsafe-container-security-override-messaging-service")

    def test_runtime_named_volume_inspection_rejects_bind_backing_options(self) -> None:
        inputs = _valid_runtime_inputs()
        name = "tn-msg-preflight-test_messaging-e2e-identity-pg"
        inputs["volume_inspects"][name]["Options"] = {
            "type": "none", "o": "bind", "device": "/host/data",
        }
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "named-volume-required-identity-postgres-/var/lib/postgresql/data")

    def test_runtime_named_volume_metadata_missing_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["volume_inspects"].clear()
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "volume-inspect-missing-identity-postgres")

    def test_runtime_named_volume_requires_inspected_driver_and_matching_source(self) -> None:
        inputs = _valid_runtime_inputs()
        volume_name = "tn-msg-preflight-test_messaging-e2e-identity-pg"
        inputs["volume_inspects"][volume_name]["Driver"] = "nfs"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "named-volume-required-identity-postgres-/var/lib/postgresql/data")

        inputs2 = _valid_runtime_inputs()
        inputs2["container_inspects"]["identity-postgres"]["Mounts"][0]["Source"] = "/host/other-source"
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.verify_running_isolation_and_ownership(**inputs2)
        self.assertEqual(ctx2.exception.code, "named-volume-required-identity-postgres-/var/lib/postgresql/data")

    def test_running_images_must_match_admitted_immutable_ids(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["firebase-emulators"]["Image"] = "sha256:" + "f" * 64
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "running-image-id-mismatch-firebase-emulators")

    def test_running_process_must_match_pinned_messaging_jar_digest(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["messaging_process_proof"]["jarSha256"] = "f" * 64
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "messaging-running-jar-digest-mismatch")

    def test_extra_network_attachment_or_port_binding_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["container_inspects"]["messaging-service"]["NetworkSettings"]["Networks"]["bridge"] = {}
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.stage, "network-attachment")

        inputs2 = _valid_runtime_inputs()
        inputs2["container_inspects"]["firebase-emulators"]["HostConfig"]["PortBindings"] = {
            "8085/tcp": [{"HostIp": "127.0.0.1", "HostPort": "8085"}]
        }
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.verify_running_isolation_and_ownership(**inputs2)
        self.assertEqual(ctx2.exception.code, "port-bindings-present-firebase-emulators")

    def test_default_route_in_ip_json_or_proc_net_route_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["messaging_routes"].append({"dst": "default", "gateway": "172.18.0.1", "dev": "eth0"})
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "default-route-present")

        inputs2 = _valid_runtime_inputs()
        inputs2["messaging_proc_net_route"] = DEFAULT_ROUTE_PROC_NET_ROUTE
        with self.assertRaises(preflight.StageFailure) as ctx2:
            preflight.verify_running_isolation_and_ownership(**inputs2)
        self.assertEqual(ctx2.exception.code, "proc-net-route-default-present")

    def test_egress_reachability_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["egress_probe_results"]["imds"] = "CONNECTED"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.stage, "egress-isolation")

    def test_metadata_probe_requires_route_failure_not_dns_failure(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["egress_probe_results"]["imds"] = "EAI_AGAIN"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "egress-not-blocked-imds(EAI_AGAIN)")

    def test_connection_refused_is_not_accepted_as_no_egress_evidence(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["egress_probe_results"]["cloud-firestore"] = "ECONNREFUSED"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.stage, "egress-isolation")

    def test_adc_in_messaging_process_environ_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["messaging_environ"]["GOOGLE_APPLICATION_CREDENTIALS"] = "/etc/adc.json"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "forbidden-var-present-GOOGLE_APPLICATION_CREDENTIALS")

    def test_unauthenticated_conversations_returning_200_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["endpoint_statuses"]["messaging_unauth_conversations"] = 200
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "messaging_unauth_conversations-expected-401-got-200")

    def test_dispatch_recovery_error_in_logs_fails_closed(self) -> None:
        inputs = _valid_runtime_inputs()
        inputs["messaging_logs"] = "WARN Firestore message dispatch recovery failed: UNAVAILABLE\n"
        with self.assertRaises(preflight.StageFailure) as ctx:
            preflight.verify_running_isolation_and_ownership(**inputs)
        self.assertEqual(ctx.exception.code, "firestore-dispatch-recovery-errors-observed")

    def test_ephemeral_sa_payload_uses_demo_project_and_non_routable_token_uri(self) -> None:
        payload = preflight.build_ephemeral_demo_sa_json(
            "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n"
        )
        self.assertEqual(payload["project_id"], "demo-tutornet")
        self.assertEqual(payload["token_uri"], preflight.NON_ROUTABLE_TOKEN_URI)
        self.assertEqual(payload["auth_uri"], preflight.NON_ROUTABLE_TOKEN_URI)

    def test_ephemeral_sa_writer_is_private_scoped_and_collision_safe(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            key_pem = "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n"
            target = preflight.write_ephemeral_demo_sa(secrets_dir, key_pem)
            self.assertEqual(target, secrets_dir / "demo-firebase-sa.json")
            if os.name == "posix":
                self.assertEqual(target.stat().st_mode & 0o777, 0o600)
            payload = json.loads(target.read_text(encoding="utf-8"))
            self.assertEqual(payload["project_id"], "demo-tutornet")
            self.assertEqual(payload["token_uri"], preflight.NON_ROUTABLE_TOKEN_URI)
            self.assertEqual(payload["private_key"], key_pem)
            target.write_text("keep-existing", encoding="utf-8")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.write_ephemeral_demo_sa(secrets_dir, key_pem)
            self.assertEqual(ctx.exception.stage, "ephemeral-sa")
            self.assertEqual(target.read_text(encoding="utf-8"), "keep-existing")

    def test_ephemeral_sa_writer_rejects_insecure_directory(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o755)
            if os.name == "posix":
                secrets_dir.chmod(0o755)
                with self.assertRaises(preflight.StageFailure) as ctx:
                    preflight.write_ephemeral_demo_sa(
                        secrets_dir,
                        "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n",
                    )
                self.assertEqual(ctx.exception.stage, "ephemeral-sa")

    def test_ephemeral_sa_validation_requires_exact_synthetic_policy(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            key_pem = "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n"
            target = preflight.write_ephemeral_demo_sa(secrets_dir, key_pem)
            self.assertEqual(preflight.validate_ephemeral_demo_sa_file(secrets_dir), target)
            payload = json.loads(target.read_text(encoding="utf-8"))
            payload["token_uri"] = "https://oauth2.googleapis.com/token"
            target.write_text(json.dumps(payload), encoding="utf-8")
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.validate_ephemeral_demo_sa_file(secrets_dir)
            self.assertEqual(ctx.exception.code, "credential-file-policy-mismatch")

    def test_ephemeral_sa_validation_blocks_missing_compose_mount(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            with self.assertRaises(preflight.StageFailure) as ctx:
                preflight.validate_ephemeral_demo_sa_file(secrets_dir)
            self.assertEqual(ctx.exception.code, "credential-file-missing-or-unsafe")

    def test_ephemeral_sa_provisioner_generates_key_in_memory(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            key_pem = "-----BEGIN PRIVATE KEY-----\nSYNTHETIC\n-----END PRIVATE KEY-----\n"
            result = type("Result", (), {"returncode": 0, "stdout": key_pem})()
            with patch("preflight.subprocess.run", return_value=result) as run:
                target = preflight.provision_ephemeral_demo_sa(secrets_dir)
            self.assertEqual(run.call_args.args[0], [
                "openssl", "genpkey", "-algorithm", "RSA", "-pkeyopt", "rsa_keygen_bits:2048"
            ])
            self.assertTrue(target.is_file())
            self.assertFalse((secrets_dir / "private-key.pem").exists())

    def test_ephemeral_sa_cli_requires_exact_run_directory_and_never_prints_key(self) -> None:
        if os.name != "posix" or not Path("/proc/self/stat").exists():
            self.skipTest("provisioning is restricted to Linux fixture hosts")
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            key_pem = "-----BEGIN PRIVATE KEY-----\nSYNTHETIC-TEST-MATERIAL\n-----END PRIVATE KEY-----\n"
            stdout = StringIO()
            with patch.dict(os.environ, {"RUN_SECRETS_DIR": str(secrets_dir)}, clear=True), \
                    patch("preflight.subprocess.run", return_value=type("Result", (), {"returncode": 0, "stdout": key_pem})()), \
                    redirect_stdout(stdout):
                exit_code = preflight.main([
                    "--mode", "provision-demo-sa", "--secrets-dir", str(secrets_dir)
                ])
            self.assertEqual(exit_code, 0)
            self.assertNotIn("SYNTHETIC-TEST-MATERIAL", stdout.getvalue())
            self.assertTrue((secrets_dir / "demo-firebase-sa.json").is_file())

    def test_ephemeral_sa_cli_fails_closed_when_openssl_fails(self) -> None:
        if os.name != "posix" or not Path("/proc/self/stat").exists():
            self.skipTest("provisioning is restricted to Linux fixture hosts")
        with tempfile.TemporaryDirectory() as tmp:
            secrets_dir = Path(tmp) / "attempt"
            secrets_dir.mkdir(mode=0o700)
            failure = type("Result", (), {"returncode": 1, "stdout": ""})()
            with patch.dict(os.environ, {"RUN_SECRETS_DIR": str(secrets_dir)}, clear=True), \
                    patch("preflight.subprocess.run", return_value=failure):
                self.assertEqual(preflight.main([
                    "--mode", "provision-demo-sa", "--secrets-dir", str(secrets_dir)
                ]), 2)
            self.assertFalse((secrets_dir / "demo-firebase-sa.json").exists())

    def test_ephemeral_sa_cli_rejects_different_output_directory(self) -> None:
        if os.name != "posix" or not Path("/proc/self/stat").exists():
            self.skipTest("provisioning is restricted to Linux fixture hosts")
        with tempfile.TemporaryDirectory() as tmp:
            configured = Path(tmp) / "attempt"
            requested = Path(tmp) / "other"
            configured.mkdir(mode=0o700)
            requested.mkdir(mode=0o700)
            with patch.dict(os.environ, {"RUN_SECRETS_DIR": str(configured)}, clear=True), \
                    patch("preflight.subprocess.run") as run:
                self.assertEqual(preflight.main([
                    "--mode", "provision-demo-sa", "--secrets-dir", str(requested)
                ]), 2)
            run.assert_not_called()
            self.assertFalse((configured / "demo-firebase-sa.json").exists())

    def test_cli_static_check_mode_writes_receipt(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            receipt = Path(tmp) / "preflight-receipt.json"
            exit_code = preflight.main(
                ["--mode", "static-check", "--repo-root", str(REPO_ROOT), "--receipt", str(receipt)]
            )
            self.assertEqual(exit_code, 0)
            data = json.loads(receipt.read_text(encoding="utf-8"))
            self.assertEqual(data["status"], "PASS_STATIC_ONLY")
            self.assertFalse(data["e10WritesEnabled"])


if __name__ == "__main__":
    unittest.main()
