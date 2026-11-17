import importlib.util
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("gate", Path(__file__).with_name("verify-test-reports.py"))
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


class ReportGateTest(unittest.TestCase):
    def fixture(self, root, skipped=0):
        for directory, names in (("surefire-reports", ["UnitTest"]),
                                 ("failsafe-reports", ["DatabaseMigrationIT", "SocialContentAcceptanceIT"])):
            folder = root / directory
            folder.mkdir()
            for name in names:
                (folder / f"TEST-{name}.xml").write_text(
                    f'<testsuite tests="1" failures="0" errors="0" skipped="{skipped}"/>')

    def test_accepts_complete_executed_reports(self):
        with tempfile.TemporaryDirectory() as folder:
            self.fixture(Path(folder))
            gate.verify(Path(folder))

    def test_rejects_skipped_test(self):
        with tempfile.TemporaryDirectory() as folder:
            self.fixture(Path(folder), skipped=1)
            with self.assertRaises(ValueError):
                gate.verify(Path(folder))

    def test_rejects_absent_reports(self):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaises(ValueError):
                gate.verify(Path(folder))

    def test_rejects_missing_acceptance_suite(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            self.fixture(root)
            (root / "failsafe-reports/TEST-SocialContentAcceptanceIT.xml").unlink()
            with self.assertRaises(ValueError):
                gate.verify(root)


if __name__ == "__main__":
    unittest.main()
