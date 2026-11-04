"""Offline regression checks: scanner output simulations never change a POM."""
import hashlib
import io
import json
from pathlib import Path
import tarfile
import tempfile
import unittest
from unittest.mock import patch

import security_ci as ci


class SecurityChecks(unittest.TestCase):
    def test_scanner_output_controls_gate_and_reports_survive(self):
        # Removing the failure propagation, the severity gate, or the empty
        # report check must break these literal expected outcomes.
        for severity, scan_status, malformed, expected in [
            (None, 0, False, 0), ("LOW", 0, False, 0),
            ("MEDIUM", 0, False, 0), ("HIGH", 0, False, 1),
            ("CRITICAL", 0, False, 1), (None, 1, False, 2),
            (None, 42, False, 2), (None, 0, True, 2),
        ]:
            with self.subTest(severity=severity, scan_status=scan_status, malformed=malformed):
                with tempfile.TemporaryDirectory() as tmp:
                    report = {"SchemaVersion": 2, "Results": [{
                        "Target": "Java", "Type": "jar", "Packages": [{"Name": "fixture"}],
                        "Vulnerabilities": [] if severity is None else [{
                            "VulnerabilityID": "TEST-ONLY-0001", "PkgName": "fixture",
                            "InstalledVersion": "1", "FixedVersion": "", "Severity": severity,
                        }],
                    }]}

                    def scanner(command, **kwargs):
                        if "sbom" in command:
                            Path(command[command.index("--output") + 1]).write_text(
                                "{}" if malformed else json.dumps(report))
                            if scan_status:
                                raise ci.subprocess.CalledProcessError(scan_status, command)
                        elif "convert" in command:
                            Path(command[command.index("--output") + 1]).write_text("simulated table")
                        return ci.subprocess.CompletedProcess(command, 0)

                    with patch.object(ci.subprocess, "run", side_effect=scanner):
                        self.assertEqual(ci.scan("sbom", "fixture.json", Path(tmp)), expected)
                    self.assertTrue((Path(tmp) / "scan.log").exists())
                    self.assertTrue((Path(tmp) / "status.json").exists())
                    if scan_status == 0 and not malformed:
                        self.assertEqual(json.loads((Path(tmp) / "trivy.json").read_text()), report)
                        self.assertTrue((Path(tmp) / "trivy.txt").exists())

    def test_empty_package_inventory_cannot_pass(self):
        with tempfile.TemporaryDirectory() as tmp:
            def scanner(command, **kwargs):
                if "sbom" in command:
                    Path(command[command.index("--output") + 1]).write_text(
                        '{"SchemaVersion":2,"Results":[]}')
                return ci.subprocess.CompletedProcess(command, 0)
            with patch.object(ci.subprocess, "run", side_effect=scanner):
                self.assertEqual(ci.scan("sbom", "fixture.json", Path(tmp)), 2)

    def test_download_error_and_checksum_mismatch_never_install(self):
        with tempfile.TemporaryDirectory() as tmp:
            with patch.object(ci.urllib.request, "urlopen", side_effect=OSError("DNS failure")):
                with patch.object(ci.time, "sleep"):
                    with self.assertRaises(OSError):
                        ci.install(Path(tmp))
            with patch.object(ci.urllib.request, "urlopen", return_value=io.BytesIO(b"tampered")):
                with self.assertRaises(ValueError):
                    ci.install(Path(tmp))
            self.assertFalse((Path(tmp) / "trivy").exists())

    def test_verified_archive_installs_only_binary(self):
        data = io.BytesIO()
        with tarfile.open(fileobj=data, mode="w:gz") as archive:
            for name in ["trivy", "../../unwanted"]:
                member = tarfile.TarInfo(name)
                member.size = 6
                archive.addfile(member, io.BytesIO(b"binary"))
        content = data.getvalue()
        with tempfile.TemporaryDirectory() as tmp:
            with patch.object(ci, "TRIVY_SHA256", hashlib.sha256(content).hexdigest()):
                with patch.object(ci.urllib.request, "urlopen", return_value=io.BytesIO(content)):
                    ci.install(Path(tmp))
            self.assertEqual((Path(tmp) / "trivy").read_bytes(), b"binary")
            self.assertEqual(sorted(p.name for p in Path(tmp).iterdir()), ["trivy"])


if __name__ == "__main__":
    unittest.main()
