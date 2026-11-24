#!/usr/bin/env python3
"""Fail delivery when tests were skipped/missing or verification artifacts are absent."""

import json
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


REQUIRED_SUITES = {
    "surefire-reports": {"com.tutornet.search.CleanArchitectureTest"},
    "failsafe-reports": {
        "com.tutornet.search.DatabaseMigrationIT",
        "com.tutornet.search.TemplateRuntimeIT",
        "com.tutornet.search.feature.SearchServiceIT",
        "com.tutornet.search.platform.persistence.PlatformPersistenceIT",
    },
}


def check_tests(target):
    totals = {}
    for directory, required in REQUIRED_SUITES.items():
        reports = sorted((target / directory).glob("TEST-*.xml"))
        if not reports:
            raise ValueError(f"No test reports in {directory}")
        seen = set()
        total = 0
        for report in reports:
            suite = ET.parse(report).getroot()
            seen.add(suite.attrib["name"])
            tests = int(suite.attrib["tests"])
            rejected = {key: int(suite.attrib[key]) for key in ("failures", "errors", "skipped")}
            if tests <= 0 or any(rejected.values()):
                raise ValueError(f"{report.name}: tests={tests}, {rejected}")
            total += tests
        if required - seen:
            raise ValueError(f"Missing required suites: {sorted(required - seen)}")
        totals[directory] = total
    return totals


def check_artifacts(target):
    coverage = ET.parse(target / "site/jacoco/jacoco.xml").getroot()
    instruction = coverage.find("counter[@type='INSTRUCTION']")
    if instruction is None:
        raise ValueError("JaCoCo instruction coverage missing")
    covered, missed = int(instruction.attrib["covered"]), int(instruction.attrib["missed"])
    if covered + missed == 0 or covered / (covered + missed) < 0.60:
        raise ValueError("Instruction coverage below the project minimum of 60%")
    sbom = json.loads((target / "classes/META-INF/sbom/application.cdx.json").read_text())
    if sbom.get("bomFormat") != "CycloneDX" or not sbom.get("components"):
        raise ValueError("CycloneDX dependency inventory missing")
    for relative in ("postman/run.log", "postman/http-samples.json"):
        if not (target / relative).is_file() or (target / relative).stat().st_size == 0:
            raise ValueError(f"Postman evidence missing: {relative}")
    if (target / "postman/test.environment.yaml").exists():
        raise ValueError("Ephemeral token environment was not cleaned up")
    if len(list(target.glob("search-service-*.jar"))) != 1:
        raise ValueError("Expected exactly one Search executable JAR")
    return round(100 * covered / (covered + missed), 2)


def main():
    target = Path(sys.argv[1] if len(sys.argv) > 1 else "target")
    try:
        totals = check_tests(target)
        coverage = check_artifacts(target)
    except (OSError, ValueError, KeyError, ET.ParseError) as error:
        print(f"Search delivery gate failed: {error}", file=sys.stderr)
        return 1
    print(f"Search delivery gate passed: {totals}; instruction coverage={coverage}%")
    return 0


if __name__ == "__main__":
    sys.exit(main())
