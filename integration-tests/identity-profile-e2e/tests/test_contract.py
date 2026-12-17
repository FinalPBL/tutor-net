from pathlib import Path
import json
import os
import re
import subprocess
import tempfile


ROOT = Path(__file__).parents[1]


def test_harness_isolated_and_loopback_bound():
    compose = (ROOT / "compose.yaml").read_text()
    assert '127.0.0.1:15432:5432' in compose
    assert '127.0.0.1:15433:5432' in compose
    assert '127.0.0.1:19094:9092' in compose
    assert '127.0.0.1:11025:1025' in compose


def test_runner_has_bounded_cleanup_and_no_production_flags():
    runner = (ROOT / "run.ps1").read_text()
    assert "finally" in runner
    assert "Stop-Process" in runner
    assert "IDENTITY_AUTH_ENABLED = 'true'" in runner
    assert "SPRING_PROFILES_ACTIVE=prod" not in runner


def test_runner_allows_a_separate_artifact_directory_for_local_replays():
    runner = (ROOT / "run.ps1").read_text()
    assert "$env:A04_ARTIFACTS_DIR" in runner
    assert "Join-Path $here 'artifacts'" in runner


def test_runner_restores_every_environment_variable_it_overrides():
    runner = (ROOT / "run.ps1").read_text()
    assigned = set(re.findall(r"\$env:([A-Z0-9_]+)\s*=", runner))
    match = re.search(r"\$environmentNames\s*=\s*@\((.*?)\)", runner, re.DOTALL)
    assert match is not None
    restored = set(re.findall(r"'([A-Z0-9_]+)'", match.group(1)))
    assert assigned <= restored


def test_profile_negative_startup_explicitly_uses_nonlocal_profile_and_insecure_kafka():
    runner = (ROOT / "run.ps1").read_text()
    assert "--spring.profiles.active=ci-negative" in runner
    assert "--spring.kafka.properties.security.protocol=PLAINTEXT" in runner


def test_profile_runner_supplies_the_configured_profile_storage_bucket():
    runner = (ROOT / "run.ps1").read_text()
    assert "$env:PROFILE_STORAGE_BUCKET = 'a04-profile'" in runner


def test_profile_runner_points_sdk_storage_at_loopback_silo():
    runner = (ROOT / "run.ps1").read_text()
    assert "$env:AWS_ENDPOINT_URL_S3 = \"http://127.0.0.1:$minioPort\"" in runner
    assert "$env:AWS_ACCESS_KEY_ID = 'a04_minio'" in runner
    assert "$env:AWS_SECRET_ACCESS_KEY = 'a04_minio_only_password'" in runner


def test_profile_runner_creates_silo_bucket_before_starting_profile():
    runner = (ROOT / "run.ps1").read_text()
    create_bucket = runner.index("mcli mb --ignore-existing local/a04-profile")
    start_profile = runner.index("$profileProcess = Start-Process java")
    assert "mcli alias set local http://127.0.0.1:9000" in runner
    assert create_bucket < start_profile


def test_profile_startup_regression_receipt_records_real_negative_and_positive_processes():
    evidence = Path(os.environ["A04_EVIDENCE_DIR"])
    receipt = json.loads((evidence / "profile-startup-regression.json").read_text())
    assert receipt == {
        "schemaVersion": 1,
        "negativeControl": {
            "processExited": True,
            "expectedKafkaValidatorFailure": True,
            "exceptionClass": "com.tutornet.profile.platform.web.error.ConfigurationException",
            "stackFrame": "com.tutornet.profile.platform.configuration.StartupConfigurationValidator.validateKafkaSecurity",
        },
        "fixedProcess": {
            "healthStatus": 200,
            "activeProfile": "test",
            "securityMode": "JWT",
            "jwtIssuerConfigured": True,
            "kafkaSecurityProtocol": "PLAINTEXT",
        },
    }


def test_suite_asserts_real_service_processes():
    suite = (ROOT / "tests" / "test_e2e.py").read_text()
    for marker in ("identity.user.created", "identity.user.provisioned", 'DLT = TOPIC + ".DLT"', "/.well-known/jwks.json", "test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile"):
        assert marker in suite


def test_failure_evidence_redacts_http_bodies_and_disables_pytest_locals():
    suite = (ROOT / "tests" / "test_e2e.py").read_text()
    runner = (ROOT / "run.ps1").read_text()
    assert "response.text" not in suite
    assert "body=[REDACTED]" in suite
    assert "assert_http_status" in suite
    assert "--showlocals" not in runner


def run_validator(junit_xml, ci_safe_dir, validate_only=True, startup_diagnostic=None):
    helper = ROOT / "validate.ps1"
    args = [
        "pwsh",
        "-NoProfile",
        "-File",
        str(helper),
        "-JUnitPath",
        str(junit_xml),
        "-CiSafeDirectory",
        str(ci_safe_dir),
    ]
    if validate_only:
        args.append("-ValidateOnly")
    if startup_diagnostic is not None:
        args.extend(["-StartupDiagnosticPath", str(startup_diagnostic)])
    return subprocess.run(
        args,
        capture_output=True,
        text=True,
        timeout=30,
    )


def test_runner_rejects_skipped_required_test():
    with tempfile.TemporaryDirectory() as directory:
        junit = Path(directory) / "junit.xml"
        junit.write_text(
            '<testsuite tests="1" failures="0" errors="0" skipped="1">'
            '<testcase classname="tests.test_e2e" name="test_harness_isolated_and_loopback_bound"><skipped /></testcase>'
            '</testsuite>'
        )
        result = run_validator(junit, Path(directory) / "ci-safe")
        assert result.returncode != 0
        assert "skipped" in (result.stdout + result.stderr).lower()


def test_runner_rejects_missing_required_test():
    with tempfile.TemporaryDirectory() as directory:
        junit = Path(directory) / "junit.xml"
        junit.write_text('<testsuite tests="0" failures="0" errors="0" skipped="0" />')
        result = run_validator(junit, Path(directory) / "ci-safe")
        assert result.returncode != 0
        assert "missing" in (result.stdout + result.stderr).lower()


def test_runner_rejects_failed_test():
    with tempfile.TemporaryDirectory() as directory:
        junit = Path(directory) / "junit.xml"
        junit.write_text(
            '<testsuite tests="1" failures="1" errors="0" skipped="0">'
            '<testcase classname="tests.test_e2e" name="test_harness_isolated_and_loopback_bound"><failure /></testcase>'
            '</testsuite>'
        )
        result = run_validator(junit, Path(directory) / "ci-safe")
        assert result.returncode != 0
        assert "failed" in (result.stdout + result.stderr).lower()


def test_runner_accepts_complete_zero_skip_inventory():
    with tempfile.TemporaryDirectory() as directory:
        junit = Path(directory) / "junit.xml"
        (Path(directory) / "ci-safe").mkdir()
        cases = "".join(
            f'<testcase classname="tests" name="{name}" />'
            for name in REQUIRED_TESTS
        )
        junit.write_text(
            f'<testsuite tests="{len(REQUIRED_TESTS)}" failures="0" errors="0" skipped="0">{cases}</testsuite>'
        )
        result = run_validator(junit, Path(directory) / "ci-safe")
        assert result.returncode == 0, result.stdout + result.stderr


def test_validator_exports_evidence_before_failed_verdict():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        junit = root / "junit.xml"
        ci_safe = root / "ci-safe"
        cases = [
            f'<testcase classname="tests" name="{name}">' + ("<failure />" if name == next(iter(REQUIRED_TESTS)) else "") + "</testcase>"
            for name in REQUIRED_TESTS
        ]
        junit.write_text(f'<testsuite tests="{len(cases)}" failures="1" errors="0" skipped="0">{"".join(cases)}</testsuite>')
        (root / "profile-service.stdout.log").write_text("safe service evidence")
        result = run_validator(junit, ci_safe, validate_only=False)
        assert result.returncode != 0
        assert (ci_safe / "junit.xml").exists()
        assert (ci_safe / "summary.md").exists()
        assert (ci_safe / "logs" / "profile-service.stdout.log").exists()


def test_validator_malformed_junit_exports_logs_without_copying_junit():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        junit = root / "junit.xml"
        ci_safe = root / "ci-safe"
        junit.write_text("<testsuite>")
        (root / "identity-service.stderr.log").write_text("startup evidence")
        result = run_validator(junit, ci_safe, validate_only=False)
        assert result.returncode != 0
        assert (ci_safe / "summary.md").exists()
        assert (ci_safe / "logs" / "identity-service.stderr.log").exists()
        assert not (ci_safe / "junit.xml").exists()


def test_validator_removes_unsafe_artifacts_when_unknown_secret_is_found():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        junit = root / "junit.xml"
        ci_safe = root / "ci-safe"
        cases = "".join(f'<testcase classname="tests" name="{name}" />' for name in REQUIRED_TESTS)
        junit.write_text(f'<testsuite tests="{len(REQUIRED_TESTS)}" failures="0" errors="0" skipped="0">{cases}</testsuite>')
        (root / "profile-service.stderr.log").write_text("clientSecret=unknown-value-123456")
        result = run_validator(junit, ci_safe, validate_only=False)
        assert result.returncode != 0
        assert not ci_safe.exists()


def test_startup_diagnostics_keep_exception_class_and_stack_but_drop_log_messages():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        profile_stdout = root / "profile.stdout.log"
        profile_stderr = root / "profile.stderr.log"
        identity_stdout = root / "identity.stdout.log"
        identity_stderr = root / "identity.stderr.log"
        output = root / "startup-diagnostics.json"
        pem_delimiter = "-" * 5
        pem_heading = f"{pem_delimiter}BEGIN PRIVATE KEY{pem_delimiter}"
        profile_stdout.write_text(
            "2026-12-03T00:00:00Z ERROR Application run failed: access_token=do-not-export-this-value\n"
            "Caused by: org.springframework.beans.factory.BeanCreationException: clientSecret=do-not-export-this-value\n"
            "\tat com.tutornet.profile.ProfileApplication.run(ProfileApplication.java:87)\n"
            f"Caused by: java.lang.IllegalStateException: {pem_heading}sensitive-content\n"
            "\tat org.springframework.boot.SpringApplication.run(SpringApplication.java:333)\n"
        )
        profile_stderr.write_text("")
        identity_stdout.write_text("Started IdentityApplication in 2.1 seconds\n")
        identity_stderr.write_text("")
        result = subprocess.run(
            [
                "pwsh",
                "-NoProfile",
                "-File",
                str(ROOT / "validate.ps1"),
                "-CaptureStartupDiagnostics",
                "-FailedComponent",
                "Profile",
                "-OutputPath",
                str(output),
                "-IdentityStdoutPath",
                str(identity_stdout),
                "-IdentityStderrPath",
                str(identity_stderr),
                "-ProfileStdoutPath",
                str(profile_stdout),
                "-ProfileStderrPath",
                str(profile_stderr),
            ],
            capture_output=True,
            text=True,
            timeout=30,
        )

        assert result.returncode == 0, result.stdout + result.stderr
        diagnostic = output.read_text()
        assert "do-not-export-this-value" not in diagnostic
        assert "sensitive-content" not in diagnostic
        assert "clientSecret" not in diagnostic
        payload = json.loads(diagnostic)
        assert payload["failedComponent"] == "Profile"
        profile = next(item for item in payload["components"] if item["name"] == "Profile")
        assert "org.springframework.beans.factory.BeanCreationException" in profile["exceptionClasses"]
        assert "java.lang.IllegalStateException" in profile["exceptionClasses"]
        assert "com.tutornet.profile.ProfileApplication.run(ProfileApplication.java:87)" in profile["stackContext"]
        assert all("message" not in item for item in payload["components"])


def test_startup_diagnostics_parse_logstash_json_and_drop_fields():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        profile_stdout = root / "profile.stdout.log"
        profile_stderr = root / "profile.stderr.log"
        identity_stdout = root / "identity.stdout.log"
        identity_stderr = root / "identity.stderr.log"
        output = root / "startup-diagnostics.json"
        profile_stdout.write_text(
            json.dumps(
                {
                    "@timestamp": "2026-12-04T00:00:00Z",
                    "level": "ERROR",
                    "message": "APPLICATION FAILED TO START: clientSecret=do-not-export-this-value",
                    "stack_trace": "org.springframework.beans.factory.BeanCreationException: access_token=do-not-export-this-value\n\tat com.tutornet.profile.ProfileApplication.run(ProfileApplication.java:87)",
                }
            )
            + "\n"
            + json.dumps(
                {
                    "level": "ERROR",
                    "message": "Caused by: java.lang.IllegalStateException: -----BEGIN PRIVATE KEY-----sensitive-content",
                    "error": {
                        "type": "java.lang.IllegalStateException",
                        "stack_trace": "\tat org.springframework.boot.SpringApplication.run(SpringApplication.java:333)",
                    },
                }
            )
            + "\n"
        )
        profile_stderr.write_text("")
        identity_stdout.write_text(json.dumps({"message": "Started IdentityApplication in 2.1 seconds"}) + "\n")
        identity_stderr.write_text("")
        result = subprocess.run(
            [
                "pwsh",
                "-NoProfile",
                "-File",
                str(ROOT / "validate.ps1"),
                "-CaptureStartupDiagnostics",
                "-FailedComponent",
                "Profile",
                "-OutputPath",
                str(output),
                "-IdentityStdoutPath",
                str(identity_stdout),
                "-IdentityStderrPath",
                str(identity_stderr),
                "-ProfileStdoutPath",
                str(profile_stdout),
                "-ProfileStderrPath",
                str(profile_stderr),
            ],
            capture_output=True,
            text=True,
            timeout=30,
        )

        assert result.returncode == 0, result.stdout + result.stderr
        diagnostic = output.read_text()
        assert "do-not-export-this-value" not in diagnostic
        assert "sensitive-content" not in diagnostic
        payload = json.loads(diagnostic)
        profile = next(item for item in payload["components"] if item["name"] == "Profile")
        assert profile["startupFailed"] is True
        assert profile["startupComplete"] is False
        assert "org.springframework.beans.factory.BeanCreationException" in profile["exceptionClasses"]
        assert "java.lang.IllegalStateException" in profile["exceptionClasses"]
        assert "com.tutornet.profile.ProfileApplication.run(ProfileApplication.java:87)" in profile["stackContext"]


def test_startup_failure_workflow_exports_only_sanitized_diagnostics_without_junit():
    runner = (ROOT / "run.ps1").read_text()
    workflow = (ROOT.parents[1] / ".github" / "workflows" / "identity-profile-e2e.yml").read_text()
    assert "Wait-ApplicationHealth 'Profile'" in runner
    assert "-CaptureStartupDiagnostics" in runner
    assert "-StartupDiagnosticPath" in workflow
    assert "artifacts/ci-safe/evidence/startup-diagnostics.json" in workflow
    assert "A04 JUnit XML is missing" not in workflow


def test_startup_failure_exports_diagnostics_without_logs_or_fabricated_junit():
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        junit = root / "junit.xml"
        ci_safe = root / "ci-safe"
        diagnostic_path = root / "evidence" / "startup-diagnostics.json"
        diagnostic_path.parent.mkdir()
        diagnostic_path.write_text(
            json.dumps(
                {
                    "schemaVersion": 1,
                    "failedComponent": "Profile",
                    "components": [
                        {
                            "name": "Identity",
                            "logAvailable": True,
                            "startupFailed": False,
                            "startupComplete": True,
                            "exceptionClasses": [],
                            "stackContext": [],
                        },
                        {
                            "name": "Profile",
                            "logAvailable": True,
                            "startupFailed": True,
                            "startupComplete": False,
                            "exceptionClasses": ["java.lang.IllegalStateException"],
                            "stackContext": ["com.tutornet.profile.ProfileApplication.run(ProfileApplication.java:87)"],
                        },
                    ],
                }
            )
        )
        secret_marker = "clientSecret=must-never-be-uploaded-123"
        (root / "profile-service.stderr.log").write_text(secret_marker)

        result = run_validator(junit, ci_safe, validate_only=False, startup_diagnostic=diagnostic_path)

        assert result.returncode != 0
        assert "junit xml is missing" in (result.stdout + result.stderr).lower()
        assert (ci_safe / "summary.md").exists()
        assert (ci_safe / "evidence" / "startup-diagnostics.json").exists()
        assert not (ci_safe / "junit.xml").exists()
        assert not list((ci_safe / "logs").glob("*"))
        assert secret_marker not in "".join(file.read_text() for file in ci_safe.rglob("*.*"))


def test_ci_artifact_allowlist_excludes_sensitive_paths():
    workflow = (ROOT.parents[1] / ".github" / "workflows" / "identity-profile-e2e.yml").read_text()
    assert "path: integration-tests/identity-profile-e2e/artifacts/" not in workflow
    assert "artifacts/ci-safe/junit.xml" in workflow
    assert "artifacts/ci-safe/logs/**" in workflow
    assert "artifacts/ci-safe/evidence/kafka-outage-recovery.json" in workflow


REQUIRED_TESTS = {
    "test_harness_isolated_and_loopback_bound",
    "test_runner_has_bounded_cleanup_and_no_production_flags",
    "test_profile_startup_regression_receipt_records_real_negative_and_positive_processes",
    "test_suite_asserts_real_service_processes",
    "test_real_identity_outbox_kafka_profile_pending_and_onboarding",
    "test_legacy_and_replay_are_idempotent_and_never_downgrade",
    "test_invalid_event_goes_to_real_dlt_without_profile_creation",
    "test_profile_postgres_outage_recovery_retry_exhaustion_and_redrive",
    "test_profile_jvm_restart_resumes_pending_event_once",
    "test_failed_identity_registration_has_no_downstream_profile",
    "test_security_boundaries_and_no_public_pending_profile",
    "test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile",
}
