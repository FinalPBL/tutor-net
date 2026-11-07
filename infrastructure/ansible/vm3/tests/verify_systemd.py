"""Render units into a disposable directory and verify syntax; never start them."""
from pathlib import Path
import shutil
import subprocess
import tempfile

import yaml
from jinja2 import Environment, StrictUndefined

ROOT = Path(__file__).resolve().parents[1]


def main():
    verifier = shutil.which("systemd-analyze")
    executable = shutil.which("true")
    if not verifier or not executable:
        raise SystemExit("NOT RUN: requires a POSIX systemd-analyze controller")
    values = yaml.safe_load((ROOT / "group_vars/vm3.yml.example").read_text())
    fixture = {}
    for name, value in values.items():
        if name.endswith("_exec"):
            fixture[name] = executable
        elif name.endswith("_service_user"):
            fixture[name] = "ops3fixture"
        else:
            fixture[name] = f"/fixture/{name}" if value is None else value
    fixture["vm3_backup_schedule"] = "daily"
    env = Environment(undefined=StrictUndefined)
    with tempfile.TemporaryDirectory(prefix="ops3-unit-syntax-") as directory:
        units = []
        for path in sorted((ROOT / "templates/systemd").glob("*.j2")):
            unit = Path(directory) / path.stem
            unit.write_text(env.from_string(path.read_text()).render(fixture) + "\n")
            units.append(str(unit))
        if len(units) != 7:
            raise AssertionError("Expected five service units and backup service/timer")
        subprocess.run([verifier, "verify", "--man=no", *units], check=True)
        print("PASS: seven rendered units verified; fixture paths/executables only")


if __name__ == "__main__":
    main()
