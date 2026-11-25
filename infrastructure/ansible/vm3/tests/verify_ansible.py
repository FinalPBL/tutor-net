"""Run from a POSIX Ansible controller: python3 tests/verify_ansible.py.

Uses only a disposable local inventory; never accepts a host or deployment input.
"""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def main():
    env = dict(os.environ, ANSIBLE_CONFIG=str(ROOT / "ansible.cfg"),
               ANSIBLE_NOCOLOR="1", PYTHONDONTWRITEBYTECODE="1")
    with tempfile.TemporaryDirectory(prefix="ops3-local-check-") as directory:
        inventory = Path(directory) / "local.json"
        inventory.write_text(json.dumps({"all": {"hosts": {"vm3": {
            "ansible_connection": "local", "ansible_python_interpreter": sys.executable
        }}}}))

        def run(playbook, *args, expected=0):
            result = subprocess.run(
                [sys.executable, "-m", "ansible.cli.playbook", "-i", str(inventory),
                 str(ROOT / "playbooks" / playbook), "-e", "@" + str(ROOT / "group_vars/vm3.yml.example"),
                 *args], env=env, text=True, capture_output=True, timeout=60)
            if result.returncode != expected:
                raise AssertionError(result.stdout + result.stderr)
            return result.stdout

        for playbook in ("validate.yml", "preflight.yml"):
            run(playbook, "--syntax-check")
            print(f"PASS syntax: {playbook}")
        for iteration in (1, 2):
            output = run("validate.yml", "--check", "--diff")
            assert "changed=0" in output and "failed=0" in output, output
            print(f"PASS assertion-only check/diff run {iteration}: changed=0")
        for enabled in (True, "false"):
            output = run("validate.yml", "--check", "-e", json.dumps({
                "vm3_apply_enabled": enabled, "vm3_apply_authorized": True,
                "vm3_live_inventory_authorized": True}), expected=2)
            assert "rejects apply" in output and "changed=0" in output, output
            print(f"PASS rejects apply override {enabled!r}")
        output = run("preflight.yml", "--check", expected=2)
        assert "read-only inventory authorization is required" in output, output
        assert "TASK [Gather host facts" not in output, output
        print("PASS unauthorized preflight stops before fact collection")


if __name__ == "__main__":
    main()
