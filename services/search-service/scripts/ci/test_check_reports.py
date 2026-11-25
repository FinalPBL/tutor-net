"""Regression tests for delivery accepting skipped or incomplete Maven runs."""

import importlib.util
from pathlib import Path
import tempfile
import unittest
import xml.etree.ElementTree as ET


spec = importlib.util.spec_from_file_location("check_reports", Path(__file__).with_name("check-reports.py"))
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)


class ReportGateTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.target = Path(self.temp.name)
        for directory, suites in gate.REQUIRED_SUITES.items():
            (self.target / directory).mkdir()
            for suite in suites:
                root = ET.Element("testsuite", name=suite, tests="1", failures="0", errors="0", skipped="0")
                ET.ElementTree(root).write(self.target / directory / f"TEST-{suite}.xml")

    def test_complete_successful_run(self):
        self.assertEqual(sum(gate.check_tests(self.target).values()), 5)

    def test_rejects_missing_search_integration_suite(self):
        (self.target / "failsafe-reports/TEST-com.tutornet.search.feature.SearchServiceIT.xml").unlink()
        with self.assertRaisesRegex(ValueError, "Missing required suites"):
            gate.check_tests(self.target)

    def test_rejects_skipped_failed_empty_and_errored_suites(self):
        report = self.target / "failsafe-reports/TEST-com.tutornet.search.DatabaseMigrationIT.xml"
        for key, value in (("skipped", "1"), ("failures", "1"), ("errors", "1"), ("tests", "0")):
            with self.subTest(key=key):
                tree = ET.parse(report)
                original = tree.getroot().attrib[key]
                tree.getroot().set(key, value)
                tree.write(report)
                with self.assertRaises(ValueError):
                    gate.check_tests(self.target)
                tree.getroot().set(key, original)
                tree.write(report)

    def test_rejects_unit_only_build(self):
        for report in (self.target / "failsafe-reports").glob("*.xml"):
            report.unlink()
        with self.assertRaisesRegex(ValueError, "No test reports"):
            gate.check_tests(self.target)
