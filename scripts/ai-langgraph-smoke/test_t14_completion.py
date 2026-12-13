from __future__ import annotations

import hashlib
import json
import unittest
from types import SimpleNamespace

from graph import (
    ExplanationFallback,
    InvalidAdapterOutput,
    T13RankingAdapter,
    T13_MODEL_ID,
    T13_MODEL_REVISION,
)
from harness import run_harness
from t14_completion import (
    T14_COMPLETION_SHA256,
    T14_ENVELOPE_SCHEMA,
    T14_EXPLANATION_SCHEMA,
    T14_MODEL_SHA256,
    T14_OUTPUT_SCHEMA_SHA256,
    T14_RUNTIME_SHA256,
    T14CompletionAdapter,
)


OWNER = "trusted-synthetic-owner"
CANDIDATE_ID = "candidate-stable-001"
EVIDENCE = {
    "schemaVersion": "tutornet.ai-llm-evidence.v1",
    "dataset": "tutornet.synthetic.v1",
    "evidence": [
        {"id": "e1", "field": "subject", "value": "mathematics", "source": "opportunity", "revision": "a1b2c3d", "provenanceTrust": "UNVERIFIED_SYNTHETIC"},
        {"id": "e2", "field": "grade", "value": "8", "source": "opportunity", "revision": "a1b2c3d", "provenanceTrust": "UNVERIFIED_SYNTHETIC"},
        {"id": "e3", "field": "deliveryMode", "value": "online", "source": "opportunity", "revision": "a1b2c3d", "provenanceTrust": "UNVERIFIED_SYNTHETIC"},
    ],
}
T14_RESULT = {
    "schemaVersion": T14_EXPLANATION_SCHEMA,
    "language": "vi",
    "extraction": {
        "schemaVersion": "tutornet.ai-llm-extraction.v1",
        "subjects": ["mathematics"],
        "grades": ["8"],
        "deliveryModes": ["online"],
        "evidenceRefs": ["e1", "e2", "e3"],
    },
    "claims": [
        {"code": "SUBJECT", "value": "mathematics", "evidenceRefs": ["e1"]},
        {"code": "GRADE", "value": "8", "evidenceRefs": ["e2"]},
        {"code": "DELIVERY_MODE", "value": "online", "evidenceRefs": ["e3"]},
    ],
    "fallback": {"used": False, "reason": None, "generator": None},
}
T14_FALLBACK = {
    "schemaVersion": T14_EXPLANATION_SCHEMA,
    "language": "vi",
    "extraction": {
        "schemaVersion": "tutornet.ai-llm-extraction.v1",
        "subjects": ["mathematics"],
        "grades": ["8"],
        "deliveryModes": ["online"],
        "evidenceRefs": ["e1", "e2", "e3"],
    },
    "claims": [
        {"code": "DELIVERY_MODE", "value": "online", "evidenceRefs": ["e3"]},
        {"code": "GRADE", "value": "8", "evidenceRefs": ["e2"]},
        {"code": "SUBJECT", "value": "mathematics", "evidenceRefs": ["e1"]},
    ],
    "fallback": {"used": True, "reason": "DEADLINE_EXCEEDED", "generator": "deterministic-v1"},
}


def fixed_validator(result, evidence):
    if evidence != EVIDENCE or result not in (T14_RESULT, T14_FALLBACK):
        raise ValueError("fixed T14 completion contract rejected fixture")
    return result


def fixture_prompt(evidence):
    return json.dumps(evidence, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def t14_envelope(
    result=T14_RESULT,
    *,
    outcome="VALIDATED",
    digest=T14_OUTPUT_SCHEMA_SHA256,
    prompt_sha256=None,
):
    fallback = outcome == "FALLBACK"
    return {
        "schemaVersion": T14_ENVELOPE_SCHEMA,
        "validatedModelOutput": None if fallback else result,
        "deterministicFallback": result if fallback else None,
        "receipt": {
            "schemaVersion": "tutornet.ai-llm-local-smoke-receipt.v1",
            "expectedRuntime": "llama.cpp",
            "expectedRuntimeVersion": "b13040",
            "runtimeArchiveSha256": T14_RUNTIME_SHA256,
            "modelArtifactSha256": T14_MODEL_SHA256,
            "runtimeExecutableSha256": T14_COMPLETION_SHA256,
            "modelOutputSchemaSha256": digest,
            "promptSha256": prompt_sha256 or hashlib.sha256(fixture_prompt(EVIDENCE).encode("utf-8")).hexdigest(),
            "outcome": outcome,
            "fallbackReason": result["fallback"]["reason"] if fallback else None,
            "modelResultSchemaVersion": None if fallback else T14_EXPLANATION_SCHEMA,
            "fallbackSchemaVersion": T14_EXPLANATION_SCHEMA if fallback else None,
        },
    }


class FixedCandidateAdapter:
    def fetch_candidates(self, tenant_id, actor_id, source_id, *, limit):
        return [{
            "candidate_id": CANDIDATE_ID,
            "owner_id": actor_id,
            "source_id": source_id,
            "eligible": True,
            "passage": "Synthetic mathematics tutor for grade 8 online",
            "subject": "mathematics",
            "grade": "8",
            "delivery_mode": "online",
        }]


def make_explainer(result=T14_RESULT, *, outcome="VALIDATED", digest=T14_OUTPUT_SCHEMA_SHA256):
    calls = []

    def run_t14(*, evidence):
        calls.append(evidence)
        return t14_envelope(
            result,
            outcome=outcome,
            digest=digest,
            prompt_sha256=hashlib.sha256(fixture_prompt(evidence).encode("utf-8")).hexdigest(),
        )

    return T14CompletionAdapter(
        run_t14=run_t14,
        build_prompt=fixture_prompt,
        validate_result=fixed_validator,
    ), calls


def make_ranker():
    calls = []

    def rank_owner_candidates(*, owner_id, authorized, query, candidates, embed):
        calls.append((owner_id, authorized, query, candidates))
        embed((("QUERY", query), *(('PASSAGE', candidate.passage) for candidate in candidates)))
        return {
            "modelId": T13_MODEL_ID,
            "revision": T13_MODEL_REVISION,
            "availability": "AVAILABLE",
            "baselineCandidateIds": [candidate.candidate_id for candidate in candidates],
            "ranked": [{"candidateId": CANDIDATE_ID, "cosine": 1.0}],
        }

    adapter = T13RankingAdapter(
        rank_owner_candidates=rank_owner_candidates,
        owner_candidate_type=lambda candidate_id, owner_id, passage, eligible: SimpleNamespace(
            candidate_id=candidate_id,
            owner_id=owner_id,
            passage=passage,
            eligible=eligible,
        ),
        embed=lambda batch: [[1.0] + [0.0] * 383 for _ in batch],
    )
    return adapter, calls


class T14FixedCompletionBridgeTests(unittest.TestCase):
    def test_exact_fixed_ids_map_to_one_authorized_candidate_in_real_graph(self):
        explainer, t14_calls = make_explainer()
        ranker, t13_calls = make_ranker()
        result = run_harness(
            state={"actor_type": "learner", "source_id": "source-synthetic-01", "query": "mathematics tutor"},
            context={
                "tenant_id": "tenant-synthetic-01",
                "actor_id": OWNER,
                "run_id": "run-synthetic-01",
                "adapter": FixedCandidateAdapter(),
                "ranker": ranker,
                "explainer": explainer,
            },
            thread_id="thread-synthetic-01",
        )

        self.assertEqual(result["paused"]["status"], "awaiting_review")
        self.assertEqual(result["paused"]["score_receipt"]["model_id"], T13_MODEL_ID)
        self.assertEqual(result["paused"]["score_receipt"]["revision"], T13_MODEL_REVISION)
        self.assertEqual(result["paused"]["explanation"]["claims"], [
            {"candidate_id": CANDIDATE_ID, "field": "subject", "value": "mathematics", "evidence_ref": f"{CANDIDATE_ID}:subject"},
            {"candidate_id": CANDIDATE_ID, "field": "grade", "value": "8", "evidence_ref": f"{CANDIDATE_ID}:grade"},
            {"candidate_id": CANDIDATE_ID, "field": "delivery_mode", "value": "online", "evidence_ref": f"{CANDIDATE_ID}:delivery_mode"},
        ])
        self.assertEqual(result["resumed"]["status"], "approved")
        self.assertEqual(result["receipt"]["graph_execution"], "REAL_LANGGRAPH")
        self.assertEqual(result["receipt"]["adapter_execution"], "INJECTED_CALLABLES")
        self.assertEqual(result["receipt"]["actual_inference"], "NOT_ASSERTED")
        self.assertEqual(t13_calls[0][0:2], (OWNER, True))
        self.assertEqual(t14_calls, [EVIDENCE])

    def test_two_model_graph_keeps_t13_rank_and_uses_t14_timeout_fallback(self):
        explainer, _ = make_explainer(T14_FALLBACK, outcome="FALLBACK")
        ranker, _ = make_ranker()
        result = run_harness(
            state={"actor_type": "learner", "source_id": "source-synthetic-01", "query": "mathematics tutor"},
            context={
                "tenant_id": "tenant-synthetic-01",
                "actor_id": OWNER,
                "run_id": "run-synthetic-02",
                "adapter": FixedCandidateAdapter(),
                "ranker": ranker,
                "explainer": explainer,
            },
            thread_id="thread-synthetic-02",
        )
        self.assertEqual(result["paused"]["score_receipt"]["engine"], "t13-owner-ranking")
        self.assertEqual(result["paused"]["score_receipt"]["model_id"], T13_MODEL_ID)
        self.assertEqual(result["paused"]["explanation_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["paused"]["explanation"]["fallback"]["reason"], "TIMEOUT")
        self.assertEqual(result["resumed"]["status"], "approved")

    def test_t14_timeout_fallback_maps_to_existing_t15_fallback(self):
        adapter, calls = make_explainer(T14_FALLBACK, outcome="FALLBACK")

        with self.assertRaises(ExplanationFallback) as raised:
            adapter.explain(
                owner_id=OWNER,
                authorized=True,
                evidence=[{
                    "candidate_id": CANDIDATE_ID,
                    "passage": "Synthetic passage",
                    "subject": "mathematics",
                    "grade": "8",
                    "delivery_mode": "online",
                }],
                ranked_candidate_ids=[CANDIDATE_ID],
            )
        self.assertEqual(raised.exception.reason, "TIMEOUT")
        self.assertEqual(calls, [EVIDENCE])

    def test_schema_digest_mismatch_fails_closed_before_mapping(self):
        adapter, _ = make_explainer(digest="0" * 64)
        with self.assertRaises(InvalidAdapterOutput):
            adapter.explain(
                owner_id=OWNER,
                authorized=True,
                evidence=[{
                    "candidate_id": CANDIDATE_ID,
                    "passage": "Synthetic passage",
                    "subject": "mathematics",
                    "grade": "8",
                    "delivery_mode": "online",
                }],
                ranked_candidate_ids=[CANDIDATE_ID],
            )

    def test_runtime_model_and_executable_digest_mismatch_fails_closed(self):
        for field in (
            "runtimeArchiveSha256",
            "modelArtifactSha256",
            "runtimeExecutableSha256",
        ):
            with self.subTest(field=field):
                envelope = t14_envelope()
                envelope["receipt"][field] = "0" * 64
                adapter = T14CompletionAdapter(
                    run_t14=lambda *, evidence: envelope,
                    build_prompt=fixture_prompt,
                    validate_result=fixed_validator,
                )
                with self.assertRaises(InvalidAdapterOutput):
                    adapter.explain(
                        owner_id=OWNER,
                        authorized=True,
                        evidence=[{
                            "candidate_id": CANDIDATE_ID,
                            "passage": "Synthetic passage",
                            "subject": "mathematics",
                            "grade": "8",
                            "delivery_mode": "online",
                        }],
                        ranked_candidate_ids=[CANDIDATE_ID],
                    )

    def test_prompt_digest_mismatch_fails_closed(self):
        envelope = t14_envelope(prompt_sha256="0" * 64)
        adapter = T14CompletionAdapter(
            run_t14=lambda *, evidence: envelope,
            build_prompt=fixture_prompt,
            validate_result=fixed_validator,
        )
        with self.assertRaises(InvalidAdapterOutput):
            adapter.explain(
                owner_id=OWNER,
                authorized=True,
                evidence=[{
                    "candidate_id": CANDIDATE_ID,
                    "passage": "Synthetic passage",
                    "subject": "mathematics",
                    "grade": "8",
                    "delivery_mode": "online",
                }],
                ranked_candidate_ids=[CANDIDATE_ID],
            )

    def test_fixed_ids_refuse_more_than_one_ranked_candidate(self):
        adapter, calls = make_explainer()
        candidate = {
            "candidate_id": CANDIDATE_ID,
            "passage": "Synthetic passage",
            "subject": "mathematics",
            "grade": "8",
            "delivery_mode": "online",
        }
        with self.assertRaises(InvalidAdapterOutput):
            adapter.explain(
                owner_id=OWNER,
                authorized=True,
                evidence=[candidate, {**candidate, "candidate_id": "candidate-2"}],
                ranked_candidate_ids=[CANDIDATE_ID, "candidate-2"],
            )
        self.assertEqual(calls, [])

    def test_fixed_schema_value_mismatch_fails_before_t14_runner(self):
        adapter, calls = make_explainer()
        with self.assertRaises(InvalidAdapterOutput):
            adapter.explain(
                owner_id=OWNER,
                authorized=True,
                evidence=[{
                    "candidate_id": CANDIDATE_ID,
                    "passage": "Unsupported synthetic values",
                    "subject": "science",
                    "grade": "9",
                    "delivery_mode": "hybrid",
                }],
                ranked_candidate_ids=[CANDIDATE_ID],
            )
        self.assertEqual(calls, [])


if __name__ == "__main__":
    unittest.main()
