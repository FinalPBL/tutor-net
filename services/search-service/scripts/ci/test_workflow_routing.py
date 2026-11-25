"""Execute the workflow's actual change detector against disposable Git histories."""

import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


WORKSPACE = Path(__file__).resolve().parents[4]


class WorkflowRoutingTest(unittest.TestCase):
    def detect(self, paths, event="push", ref="refs/heads/dev"):
        workflow = (WORKSPACE / ".github/workflows/ci.yml").read_text()
        block = workflow.split("      - name: Detect changes\n", 1)[1].split("        run: |\n", 1)[1]
        lines = []
        for line in block.splitlines():
            if line and not line.startswith("          "):
                break
            lines.append(line[10:])
        script = "\n".join(lines)
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)

            def git(*args):
                return subprocess.check_output(["git", *args], cwd=root, stderr=subprocess.DEVNULL).decode().strip()

            git("init", "-q")
            git("config", "user.name", "Search routing test")
            git("config", "user.email", "search-ci@example.test")
            # Only file names are needed to exercise the existing matrix detector.
            for service in ("profile-service", "search-service"):
                path = root / "services" / service / "pom.xml"
                path.parent.mkdir(parents=True)
                path.write_text("fixture")
            git("add", ".")
            git("commit", "-qm", "baseline")
            base = git("rev-parse", "HEAD")
            for relative in paths:
                path = root / relative
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text("changed fixture")
            git("add", ".")
            git("commit", "-qm", "change")
            head = git("rev-parse", "HEAD")
            for expression, value in {
                "github.event_name": event,
                "github.ref": ref,
                "github.event.pull_request.base.sha": base,
                "github.event.before": base,
            }.items():
                script = script.replace("${{ " + expression + " }}", value)
            output = root / "outputs"
            result = subprocess.run(
                ["bash", "-euo", "pipefail", "-c", script], cwd=root,
                env={**os.environ, "GITHUB_SHA": head, "GITHUB_OUTPUT": str(output)},
                capture_output=True, text=True,
            )
            self.assertEqual(result.returncode, 0, result.stderr)
            return dict(line.split("=", 1) for line in output.read_text().splitlines())

    def test_search_change_uses_only_search_job(self):
        result = self.detect(["services/search-service/README.md"])
        self.assertEqual(result["search"], "true")
        self.assertEqual(json.loads(result["services"]), [])

    def test_mixed_pull_request_preserves_other_service_matrix(self):
        result = self.detect(["services/search-service/README.md", "services/profile-service/README.md"], "pull_request")
        self.assertEqual(result["search"], "true")
        self.assertEqual(json.loads(result["services"]), ["profile-service"])

    def test_unrelated_changes_do_not_run_search(self):
        self.assertEqual(self.detect(["README.md"])["search"], "false")

    def test_manual_run_verifies_search(self):
        self.assertEqual(self.detect(["README.md"], "workflow_dispatch")["search"], "true")

    def test_feature_push_does_not_publish_or_build_other_components(self):
        result = self.detect([".github/workflows/ci.yml"], ref="refs/heads/feat/search-service")
        self.assertEqual(result["search"], "true")
        self.assertEqual(json.loads(result["services"]), [])
        for key in ("template", "generator", "ci", "minio_image"):
            self.assertEqual(result[key], "false", key)
