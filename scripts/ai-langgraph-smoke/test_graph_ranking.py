import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ai-model-smoke"))
from graph_ranking import run_local_e5_graph


class OwnerFacts:
    def __init__(self, *, owner="test-learner", eligible=True):
        self.owner = owner
        self.eligible = eligible

    def fetch_candidates(self, tenant_id, actor_id, source_id, *, limit):
        return [
            {
                "candidate_id": "test-candidate",
                "owner_id": self.owner,
                "source_id": source_id,
                "eligible": self.eligible,
                "passage": "synthetic tutor passage",
                "subject": "mathematics",
                "grade": "10",
                "delivery_mode": "ONLINE",
            }
        ]


class LocalE5GraphTest(unittest.TestCase):
    def test_documented_cli_reports_unconfigured(self):
        script = Path(__file__).resolve().parents[1] / "ai-model-smoke" / "graph_ranking.py"
        result = subprocess.run(
            [sys.executable, "-B", str(script)], capture_output=True, text=True, check=False, timeout=20,
        )
        self.assertEqual(result.returncode, 1)
        self.assertTrue(result.stdout, result.stderr)
        self.assertEqual(json.loads(result.stdout)["e5_status"], "UNCONFIGURED")

    def run_graph(self, artifact_dir=None, facts=None):
        return run_local_e5_graph(
            state={"actor_type": "learner", "source_id": "test-opportunity", "query": "synthetic learner question"},
            context={"tenant_id": "test-tenant", "actor_id": "test-learner", "run_id": "test-run",
                     "adapter": facts or OwnerFacts(), "ranker": None, "explainer": None},
            artifact_dir=artifact_dir,
        )

    def test_unconfigured_ranking_is_explicit(self):
        result = self.run_graph()
        self.assertEqual(result["graph_status"], "awaiting_review")
        self.assertEqual(result["e5_status"], "UNCONFIGURED")
        self.assertEqual(result["score_method"], "rule_fallback")
        self.assertIsNone(result["model_revision"])
        self.assertEqual(result["ranked_candidate_ids"], ["test-candidate"])
        self.assertEqual(result["qwen_inference"], "NOT_RUN")

    def test_configured_missing_bundle_is_reported_without_leaking_inputs(self):
        with tempfile.TemporaryDirectory() as artifacts:
            result = self.run_graph(Path(artifacts))
        self.assertEqual(result["e5_status"], "FALLBACK")
        self.assertEqual(result["e5_error_code"], "ARTIFACT_MISSING")
        self.assertEqual(result["score_method"], "rule_fallback")
        for private in (artifacts, "test-learner", "test-opportunity",
                        "synthetic learner question", "synthetic tutor passage"):
            self.assertNotIn(private, json.dumps(result))

    def test_rejected_facts_do_not_reach_artifact_admission(self):
        with tempfile.TemporaryDirectory() as artifacts:
            for facts, status in (
                (OwnerFacts(owner="different-owner"), "invalid_evidence"),
                (OwnerFacts(eligible=False), "no_eligible_candidates"),
            ):
                with self.subTest(status=status):
                    result = self.run_graph(Path(artifacts), facts)
                    self.assertEqual(result["graph_status"], status)
                    self.assertEqual(result["e5_status"], "NOT_RUN")
                    self.assertIsNone(result["e5_error_code"])
                    self.assertEqual(result["ranked_candidate_ids"], [])
