"""Fail closed on missing, empty, failed or skipped Maven test suites."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET


def verify(target):
    totals = dict.fromkeys(("tests", "failures", "errors", "skipped"), 0)
    for directory in ("surefire-reports", "failsafe-reports"):
        reports = list((target / directory).glob("TEST-*.xml"))
        if not reports:
            raise ValueError(f"Missing reports: {directory}")
        for path in reports:
            suite = ET.parse(path).getroot()
            values = {key: int(suite.get(key, "0")) for key in totals}
            if values["tests"] == 0 or any(values[k] for k in ("failures", "errors", "skipped")):
                raise ValueError(f"Unacceptable suite {path}: {values}")
            for key, value in values.items():
                totals[key] += value
    for required in ("DatabaseMigrationIT", "SocialContentAcceptanceIT"):
        if not list((target / "failsafe-reports").glob(f"TEST-*{required}.xml")):
            raise ValueError(f"Required acceptance suite missing: {required}")
    print(totals)


if __name__ == "__main__":
    try:
        verify(Path(sys.argv[1]) if len(sys.argv) > 1 else Path("target"))
    except (ValueError, ET.ParseError) as error:
        sys.exit(str(error))
