from pathlib import Path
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


def test_suite_asserts_real_service_processes():
    suite = (ROOT / "tests" / "test_e2e.py").read_text()
    for marker in ("identity.user.created", "identity.user.provisioned", 'DLT = TOPIC + ".DLT"', "/.well-known/jwks.json", "test_identity_kafka_outage_recovers_same_outbox_event_and_provisions_profile"):
        assert marker in suite


def run_validator(junit_xml, ci_safe_dir):
    helper = ROOT / "validate.ps1"
    return subprocess.run(
        [
            "pwsh",
            "-NoProfile",
            "-File",
            str(helper),
            "-JUnitPath",
            str(junit_xml),
            "-CiSafeDirectory",
            str(ci_safe_dir),
            "-ValidateOnly",
        ],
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


def test_ci_artifact_allowlist_excludes_sensitive_paths():
    workflow = (ROOT.parents[1] / ".github" / "workflows" / "identity-profile-e2e.yml").read_text()
    assert "path: integration-tests/identity-profile-e2e/artifacts/" not in workflow
    assert "artifacts/ci-safe/junit.xml" in workflow
    assert "artifacts/ci-safe/logs/**" in workflow
    assert "artifacts/ci-safe/evidence/kafka-outage-recovery.json" in workflow


REQUIRED_TESTS = {
    "test_harness_isolated_and_loopback_bound",
    "test_runner_has_bounded_cleanup_and_no_production_flags",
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
