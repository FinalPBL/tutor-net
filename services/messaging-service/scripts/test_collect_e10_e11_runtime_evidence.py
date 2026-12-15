import base64
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch


SCRIPT = Path(__file__).with_name("collect_e10_e11_runtime_evidence.py")
SPEC = importlib.util.spec_from_file_location("messaging_runtime_collector", SCRIPT)
collector = importlib.util.module_from_spec(SPEC)
assert SPEC and SPEC.loader
SPEC.loader.exec_module(collector)


class RuntimeCollectorTests(unittest.TestCase):
    def test_proc_environ_is_parsed_without_decoding_secret_values_into_receipts(self):
        environ = collector.parse_proc_environ(
            b"FIREBASE_PROJECT_ID=demo-tutornet\0FIREBASE_CREDENTIALS_FILE=/run/secrets/demo.json\0"
            b"FIREBASE_SERVICE_ACCOUNT_ID=\0GOOGLE_APPLICATION_CREDENTIALS=/secret/path\0"
        )
        self.assertEqual(environ["FIREBASE_PROJECT_ID"], "demo-tutornet")
        self.assertEqual(environ["FIREBASE_SERVICE_ACCOUNT_ID"], "")
        self.assertEqual(environ["GOOGLE_APPLICATION_CREDENTIALS"], "[REDACTED]")
        self.assertNotIn("/secret/path", repr(environ))

    def test_proc_environ_rejects_malformed_or_duplicate_keys(self):
        for payload in (b"broken\0", b"X=1\0X=2\0"):
            with self.subTest(payload=payload), self.assertRaises(collector.CollectionBlocked):
                collector.parse_proc_environ(payload)

    def test_route_and_http_observations_require_complete_parseable_results(self):
        routes = collector.parse_ip_routes('[{"dst":"172.18.0.0/16","dev":"eth0","scope":"link"}]')
        self.assertEqual(routes, [{"dst": "172.18.0.0/16", "dev": "eth0", "scope": "link"}])
        self.assertEqual(collector.parse_http_status("HTTP/1.1 401 Unauthorized\r\n"), 401)
        with self.assertRaises(collector.CollectionBlocked):
            collector.parse_ip_routes("[]")
        with self.assertRaises(collector.CollectionBlocked):
            collector.parse_http_status("connection failed")
        with self.assertRaisesRegex(collector.CollectionBlocked, "redirect-or-multiple-http-responses"):
            collector.parse_http_status("HTTP/1.1 302 Found\r\nHTTP/1.1 200 OK\r\n")
        with self.assertRaisesRegex(collector.CollectionBlocked, "redirect-http-status-forbidden"):
            collector.parse_http_status("HTTP/1.1 302 Found\r\n")

    def test_egress_probe_accepts_only_verifier_supported_network_errors(self):
        self.assertEqual(collector.parse_egress_failure(1, "wget: Network unreachable"), "ENETUNREACH")
        self.assertEqual(collector.parse_egress_failure(1, "wget: bad address 'x'"), "EAI_NONAME")
        for code, output in ((0, "connected"), (1, "Connection refused"), (1, "timed out")):
            with self.subTest(output=output), self.assertRaises(collector.CollectionBlocked):
                collector.parse_egress_failure(code, output)

    def test_read_command_guard_rejects_any_write_shaped_http_or_compose_action(self):
        project = "tn-msg-e2e-ab12cd34"
        compose = ["docker", "compose", "--project-name", project, "--file", "integration-tests/messaging-e2e/compose.internal.yaml"]
        container = "a" * 64
        good = (
            compose + ["ps", "--all", "--quiet", "messaging-service"],
            ["docker", "exec", container, "cat", "/proc/1/stat"],
            ["docker", "exec", container, "wget", "-S", "--spider", "-T", "5", "http://169.254.169.254/"],
            ["docker", "logs", "--tail", "500", container],
        )
        for command in good:
            with self.subTest(allowed=command):
                collector.validate_read_command(command)
        for command in collector.docker_read_commands(project, "messaging-service"):
            collector.validate_read_command(command)
        with self.assertRaisesRegex(collector.CollectionBlocked, "not-owned-by-compose-project"):
            collector.validate_read_command(
                ["docker", "exec", container, "cat", "/proc/1/stat"],
                allowed_container_ids={"b" * 64},
            )
        for command in (
            compose + ["up", "-d"],
            compose + ["exec", "messaging-service", "cat", "/proc/1/stat", "ps"],
            compose + ["config", "--services"],
            compose + ["ps", "--all", "--quiet", "messaging-service", "--format", "json"],
            ["docker", "unrelated", "exec", container, "cat", "/proc/1/stat"],
            ["docker", "exec", container, "curl", "-X", "POST", "http://messaging-service:8080/api/v1/conversations"],
            ["docker", "exec", container, "wget", "--post-data=x", "http://messaging-service/"],
            ["docker", "exec", container, "wget", "-S", "--spider", "-T", "5", "http://attacker.invalid/"],
            ["docker", "exec", container, "wget", "-S", "--spider", "-T", "5", "--no-check-certificate", "http://169.254.169.254/"],
            ["docker", "logs", "--tail", "500", container, "--follow"],
            ["docker", "compose", "--project-name", project, "--file", "other.yaml", "ps", "--all", "--quiet", "messaging-service"],
        ):
            with self.subTest(command=command), self.assertRaises(collector.CollectionBlocked):
                collector.validate_read_command(command)

    def test_log_summary_never_returns_arbitrary_or_json_credential_contents(self):
        raw = '{"private_key": "do-not-persist-this", "message": "ok"}\n'
        summary = collector.sanitize_logs(raw)
        self.assertNotIsInstance(summary, str)
        self.assertEqual(summary["lineCount"], 1)
        self.assertEqual(summary["sha256"], __import__("hashlib").sha256(raw.encode()).hexdigest())
        self.assertNotIn("do-not-persist-this", repr(summary))
        self.assertFalse(summary["dispatchRecoveryErrorObserved"])
        self.assertTrue(collector.sanitize_logs("Firestore message dispatch recovery failed")["dispatchRecoveryErrorObserved"])
        with self.assertRaisesRegex(collector.CollectionBlocked, "size-limit"):
            collector.sanitize_logs("x" * (collector.MAX_LOG_BYTES + 1))

    def test_container_snapshot_recheck_detects_id_state_pid_and_process_changes(self):
        original = {"Id": "a" * 64, "State": {"Running": True, "Pid": 321}, "Config": {"Labels": {
            "com.docker.compose.project": "tn-msg-e2e-ab12cd34",
            "com.docker.compose.service": "messaging-service",
        }}}
        receipt = {"containerId": "a" * 64, "pid": 321, "startTicks": "42"}
        collector.assert_container_snapshot_stable(
            "messaging-service", original, original, receipt,
            project="tn-msg-e2e-ab12cd34", read_start_ticks=lambda pid: "42",
        )
        variants = (
            {**original, "Id": "b" * 64},
            {**original, "State": {"Running": False, "Pid": 321}},
            {**original, "State": {"Running": True, "Pid": 322}},
            {**original, "NetworkSettings": {"Networks": {"unexpected": {}}}},
        )
        for latest in variants:
            with self.subTest(latest=latest), self.assertRaises(collector.CollectionBlocked):
                collector.assert_container_snapshot_stable(
                    "messaging-service", original, latest, receipt,
                    project="tn-msg-e2e-ab12cd34", read_start_ticks=lambda pid: "42",
                )
        with self.assertRaisesRegex(collector.CollectionBlocked, "process-start-ticks-changed"):
            collector.assert_container_snapshot_stable(
                "messaging-service", original, original, receipt,
                project="tn-msg-e2e-ab12cd34", read_start_ticks=lambda pid: "43",
            )

    def test_blocked_preflight_stops_before_any_docker_collection(self):
        with tempfile.TemporaryDirectory() as temp:
            attempt = Path(temp) / "messaging-e2e-attempt.ab12cd34"
            attempt.mkdir(mode=0o700)
            (attempt / "preflight-receipt.json").write_text(
                json.dumps({"status": "BLOCKED", "e10WritesEnabled": False}), encoding="utf-8"
            )
            runner = Mock()
            with unittest.mock.patch.object(collector, "_private_attempt_dir", return_value=attempt), \
                    unittest.mock.patch.object(collector, "load_verifier", return_value=Mock()):
                with self.assertRaisesRegex(collector.CollectionBlocked, "successful-read-only-preflight"):
                    collector.collect_evidence(
                        repo_root=Path(temp), project="tn-msg-e2e-ab12cd34", attempt_dir=attempt,
                        env={}, runner=runner,
                    )
            runner.assert_not_called()
            self.assertFalse((attempt / "launch-receipt.json").exists())
            self.assertFalse((attempt / "runtime-evidence.json").exists())

    def test_project_name_must_be_exact_owned_run_id(self):
        for project in ("default", "tutornet", "tn-msg-e2e-../bad", "tn-msg-e2e-"):
            with self.subTest(project=project), self.assertRaises(collector.CollectionBlocked):
                collector.validate_project_name(project)

    def test_parsers_fail_closed_on_missing_or_secret_bearing_process_data(self):
        with self.assertRaises(collector.CollectionBlocked):
            collector.parse_json_object("not-json", "inspect")
        with self.assertRaises(collector.CollectionBlocked):
            collector.parse_proc_stat("1 (bad")
        summary = collector.sanitize_logs("Authorization: Bearer abc.def")
        self.assertNotIn("abc.def", repr(summary))
        parts = (b'{"alg":"HS256"}', b'{"sub":"synthetic-test-user"}', b"unsigned fixture")
        jwt = ".".join(base64.urlsafe_b64encode(part).decode("ascii").rstrip("=") for part in parts)
        self.assertNotIn(jwt, repr(collector.sanitize_logs(f"auth response {jwt}")))

    def test_only_allowlisted_docker_read_commands_are_supported(self):
        commands = collector.docker_read_commands("tn-msg-e2e-ab12cd34", "messaging-service")
        self.assertTrue(commands)
        for command in commands:
            self.assertEqual(command[0], "docker")
            self.assertFalse(set(command) & {"up", "run", "pull", "start", "stop", "rm", "exec-write"})

    def test_verifier_failure_leaves_both_receipt_files_absent(self):
        with tempfile.TemporaryDirectory() as temp:
            verifier = Mock()
            with unittest.mock.patch.object(collector, "_validate_evidence", side_effect=collector.CollectionBlocked("proof-missing")):
                with self.assertRaises(collector.CollectionBlocked):
                    collector.validate_and_publish({}, verifier=verifier, attempt_dir=Path(temp))
            verifier.write_receipt.assert_not_called()
            self.assertFalse(any(Path(temp).iterdir()))

    def test_second_staged_receipt_failure_publishes_neither_file(self):
        with tempfile.TemporaryDirectory() as temp:
            verifier = Mock()
            def write(path, value):
                if path.name == "runtime-evidence.json":
                    raise OSError("simulated second receipt write failure")
                Path(path).write_text(json.dumps(value), encoding="utf-8")
            verifier.write_receipt.side_effect = write
            evidence = {
                "projectName": "tn-msg-e2e-ab12cd34", "preflightReceiptSha256": "a" * 64,
                "owned_process_receipt": {},
            }
            result = {
                "network": "tn-msg-e2e-ab12cd34_messaging_e2e_internal", "ownership": {},
            }
            with patch.object(collector, "_validate_evidence", return_value=result):
                with self.assertRaisesRegex(OSError, "second receipt"):
                    collector.validate_and_publish(evidence, verifier=verifier, attempt_dir=Path(temp))
            self.assertFalse((Path(temp) / "launch-receipt.json").exists())
            self.assertFalse((Path(temp) / "runtime-evidence.json").exists())

    def test_second_final_publish_failure_rolls_back_first_receipt(self):
        with tempfile.TemporaryDirectory() as temp:
            verifier = Mock()
            verifier.write_receipt.side_effect = lambda path, value: Path(path).write_text(json.dumps(value), encoding="utf-8")
            evidence = {
                "projectName": "tn-msg-e2e-ab12cd34", "preflightReceiptSha256": "a" * 64,
                "owned_process_receipt": {},
            }
            result = {"network": "tn-msg-e2e-ab12cd34_messaging_e2e_internal", "ownership": {}}
            real_link = __import__("os").link
            calls = 0
            def fail_second_link(source, target, **kwargs):
                nonlocal calls
                calls += 1
                if calls == 2:
                    raise OSError("simulated final publish failure")
                return real_link(source, target, **kwargs)
            with patch.object(collector, "_validate_evidence", return_value=result), patch.object(collector.os, "link", side_effect=fail_second_link):
                with self.assertRaisesRegex(OSError, "final publish"):
                    collector.validate_and_publish(evidence, verifier=verifier, attempt_dir=Path(temp))
            self.assertFalse((Path(temp) / "launch-receipt.json").exists())
            self.assertFalse((Path(temp) / "runtime-evidence.json").exists())

    def test_successful_validation_publishes_both_receipts_with_verifier_result(self):
        with tempfile.TemporaryDirectory() as temp:
            result = {
                "network": "tn-msg-e2e-ab12cd34_messaging_e2e_internal",
                "networkInternal": True,
                "ownership": {"messaging-service": {"containerId": "id", "pid": 9, "startTicks": "1"}},
                "endpointStatuses": {"messaging_readiness": 200},
            }
            evidence = {
                "projectName": "tn-msg-e2e-ab12cd34",
                "preflightReceiptSha256": "a" * 64,
                "owned_process_receipt": {"messaging-service": {"containerId": "id", "pid": 9, "startTicks": "1"}},
            }
            verifier = Mock()
            verifier.write_receipt.side_effect = lambda path, value: Path(path).write_text(json.dumps(value))
            with unittest.mock.patch.object(collector, "_validate_evidence", return_value=result):
                actual = collector.validate_and_publish(evidence, verifier=verifier, attempt_dir=Path(temp))
            self.assertEqual(actual, result)
            launch = json.loads((Path(temp) / "launch-receipt.json").read_text())
            runtime = json.loads((Path(temp) / "runtime-evidence.json").read_text())
            self.assertEqual(launch["status"], "VALIDATED_READ_ONLY_RUNTIME_OWNERSHIP")
            self.assertEqual(runtime["verification"], result)
            self.assertEqual(runtime["evidence"], evidence)


if __name__ == "__main__":
    unittest.main()
