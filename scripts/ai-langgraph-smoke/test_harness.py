from __future__ import annotations

import unittest

from harness import run_harness
from test_graph import CandidateAdapterDouble, ExplanationAdapterDouble, RankingAdapterDouble


class HarnessReceiptTests(unittest.TestCase):
    def test_receipt_distinguishes_real_graph_from_synthetic_adapter_execution(self):
        result = run_harness(
            state={"actor_type": "learner", "source_id": "source-test", "query": "Math"},
            context={
                "tenant_id": "tenant-secret-test",
                "actor_id": "actor-secret-test",
                "run_id": "run-secret-test",
                "adapter": CandidateAdapterDouble(["candidate-secret-test"]),
                "ranker": RankingAdapterDouble(),
                "explainer": ExplanationAdapterDouble(),
            },
            thread_id="thread-secret-test",
        )

        self.assertEqual(result["receipt"]["schema"], "tutornet.ai-langgraph-run-receipt.v1")
        self.assertEqual(result["receipt"]["graph_execution"], "REAL_LANGGRAPH")
        self.assertEqual(result["receipt"]["checkpoint_backend"], "InMemorySaver")
        self.assertEqual(result["receipt"]["adapter_execution"], "INJECTED_CALLABLES")
        self.assertEqual(result["receipt"]["actual_inference"], "NOT_ASSERTED")
        self.assertEqual(result["receipt"]["paused_status"], "awaiting_review")
        self.assertEqual(result["receipt"]["resumed_status"], "approved")
        receipt_text = str(result["receipt"])
        for secret in ("tenant-secret-test", "actor-secret-test", "run-secret-test", "thread-secret-test", "candidate-secret-test"):
            self.assertNotIn(secret, receipt_text)
