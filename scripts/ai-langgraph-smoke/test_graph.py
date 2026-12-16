from __future__ import annotations

import unittest
from dataclasses import dataclass
from typing import Any

from langgraph.checkpoint.memory import InMemorySaver

from graph import (
    AdapterUnavailable,
    CheckpointOwnerMismatch,
    GraphContext,
    InMemoryCheckpointOwners,
    MAX_CANDIDATES,
    T13RankingAdapter,
    build_graph,
)


class CountingInMemorySaver(InMemorySaver):
    def __init__(self) -> None:
        super().__init__()
        self.read_count = 0

    def get_tuple(self, config):
        self.read_count += 1
        return super().get_tuple(config)


class CandidateAdapterDouble:
    def __init__(
        self,
        candidates: list[Any] | None = None,
        error: Exception | None = None,
        *,
        ignore_limit: bool = False,
    ):
        self.candidates = candidates or []
        self.error = error
        self.ignore_limit = ignore_limit
        self.calls: list[tuple[str, str, str, int]] = []

    def fetch_candidates(
        self, tenant_id: str, actor_id: str, source_id: str, *, limit: int
    ) -> list[dict[str, Any]]:
        self.calls.append((tenant_id, actor_id, source_id, limit))
        if self.error is not None:
            raise self.error
        candidates = self.candidates if self.ignore_limit else self.candidates[:limit]
        result = []
        for candidate in candidates:
            if isinstance(candidate, str):
                candidate = {"candidate_id": candidate}
            result.append(
                {
                    "candidate_id": candidate.get("candidate_id"),
                    "owner_id": candidate.get("owner_id", actor_id),
                    "source_id": candidate.get("source_id", source_id),
                    "eligible": candidate.get("eligible", True),
                    "passage": candidate.get("passage", "Math tutoring"),
                    "subject": candidate.get("subject", "Math"),
                    "grade": candidate.get("grade", "Grade 8"),
                    "delivery_mode": candidate.get("delivery_mode", "ONLINE"),
                }
            )
        return result


class RankingAdapterDouble:
    def __init__(self, error: Exception | None = None) -> None:
        self.error = error
        self.calls: list[tuple[str, str, list[dict[str, str]]]] = []

    def rank(self, *, owner_id: str, authorized: bool, query: str, candidates: list[dict[str, str]]):
        self.authorized = authorized
        self.calls.append((owner_id, query, candidates))
        if self.error is not None:
            raise self.error
        return {
            "engine": "test-double",
            "ranked": [
                {"candidate_id": item["candidate_id"], "score": 0.75}
                for item in candidates
            ],
        }


class ExplanationAdapterDouble:
    def __init__(
        self,
        error: Exception | None = None,
        invalid: bool = False,
        fields: tuple[str, ...] = ("subject", "grade", "delivery_mode"),
    ) -> None:
        self.error = error
        self.invalid = invalid
        self.fields = fields
        self.calls: list[tuple[list[dict[str, str]], list[str]]] = []

    def explain(
        self,
        *,
        owner_id: str,
        authorized: bool,
        evidence: list[dict[str, str]],
        ranked_candidate_ids: list[str],
    ):
        self.owner_id = owner_id
        self.authorized = authorized
        self.calls.append((evidence, ranked_candidate_ids))
        if self.error is not None:
            raise self.error
        if self.invalid:
            return {
                "schema_version": "tutornet.ai.recommendation-explanation.v1",
                "claims": [{
                    "candidate_id": evidence[0]["candidate_id"], "field": "subject",
                    "value": "Fabricated", "evidence_ref": f"{evidence[0]['candidate_id']}:subject",
                }],
                "fallback": {"used": False, "reason": None, "generator": None},
            }
        return {
            "schema_version": "tutornet.ai.recommendation-explanation.v1",
            "claims": [
                {
                    "candidate_id": item["candidate_id"],
                    "field": field,
                    "value": item[field],
                    "evidence_ref": f"{item['candidate_id']}:{field}",
                }
                for item in evidence
                for field in self.fields
            ],
            "fallback": {"used": False, "reason": None, "generator": None},
        }


@dataclass(frozen=True)
class SyntheticT13OwnerCandidate:
    candidate_id: str
    owner_id: str
    passage: str
    eligible: bool


def make_context(
    adapter: CandidateAdapterDouble | None,
    *,
    tenant_id: str = "tenant-test",
    actor_id: str = "actor-test",
    run_id: str = "run-test",
    ranker: RankingAdapterDouble | None = None,
    explainer: ExplanationAdapterDouble | None = None,
) -> GraphContext:
    return {
        "tenant_id": tenant_id,
        "actor_id": actor_id,
        "run_id": run_id,
        "adapter": adapter,
        "ranker": ranker,
        "explainer": explainer,
    }


def make_input(
    actor_type: str = "learner",
    source_id: str | None = "source-test",
    query: str | None = "Math tutor",
):
    return {"actor_type": actor_type, "source_id": source_id, "query": query}


class LangGraphSmokeTests(unittest.TestCase):
    def setUp(self) -> None:
        self.saver = CountingInMemorySaver()
        self.runner = build_graph(
            checkpointer=self.saver, owner_registry=InMemoryCheckpointOwners()
        )
        self.thread_id = self.id()

    def start(self, adapter: CandidateAdapterDouble | None, **kwargs):
        context = make_context(adapter, **kwargs.pop("context_fields", {}))
        result = self.runner.start(
            kwargs.pop("state", make_input(kwargs.pop("actor_type", "learner"), kwargs.pop("source_id", "source-test"))),
            context=context,
            thread_id=kwargs.pop("thread_id", self.thread_id),
            namespace=kwargs.pop("namespace", "tutornet.ai.recommendation.v1"),
        )
        self.assertEqual(kwargs, {})
        return result, context

    def test_invalid_actor_exits_before_adapter(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])

        result, _ = self.start(adapter, actor_type="admin")

        self.assertEqual(result["status"], "invalid_actor")
        self.assertEqual(adapter.calls, [])

    def test_missing_source_exits_before_adapter(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])

        result, _ = self.start(adapter, source_id=None)

        self.assertEqual(result["status"], "missing_source")
        self.assertEqual(adapter.calls, [])

    def test_no_candidates_is_a_terminal_branch(self) -> None:
        adapter = CandidateAdapterDouble()

        result, _ = self.start(adapter)

        self.assertEqual(result["status"], "no_candidates")
        self.assertEqual(
            adapter.calls,
            [("tenant-test", "actor-test", "source-test", MAX_CANDIDATES)],
        )

    def test_missing_adapter_is_a_terminal_fallback(self) -> None:
        result, _ = self.start(None)

        self.assertEqual(result["status"], "adapter_unavailable")

    def test_explicit_adapter_failure_is_a_terminal_fallback(self) -> None:
        adapter = CandidateAdapterDouble(error=AdapterUnavailable("offline"))

        result, _ = self.start(adapter)

        self.assertEqual(result["status"], "adapter_unavailable")

    def test_timeout_uses_adapter_unavailable_fallback(self) -> None:
        adapter = CandidateAdapterDouble(error=TimeoutError("candidate-secret"))

        result, _ = self.start(adapter)

        self.assertEqual(result["status"], "adapter_unavailable")
        self.assertEqual(result["candidate_ids"], [])

    def test_generic_adapter_failure_propagates_without_candidate_state(self) -> None:
        adapter = CandidateAdapterDouble(error=RuntimeError("adapter failure"))

        with self.assertRaisesRegex(RuntimeError, "adapter failure"):
            self.start(adapter)

    def test_candidate_branch_checkpoints_and_resumes_for_matching_owner(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1", "candidate-2"])
        paused, context = self.start(adapter)
        self.assertEqual(paused["status"], "awaiting_review")

        resumed = self.runner.resume(
            {"approved": True}, context=context, thread_id=self.thread_id
        )

        self.assertEqual(resumed["status"], "approved")
        self.assertEqual(resumed["candidate_ids"], ["candidate-1", "candidate-2"])
        self.assertEqual(len(adapter.calls), 1)

    def test_rejection_resume_is_terminal(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        _, context = self.start(adapter)

        rejected = self.runner.resume(
            {"approved": False}, context=context, thread_id=self.thread_id
        )

        self.assertEqual(rejected["status"], "rejected")
        self.assertEqual(rejected["candidate_ids"], ["candidate-1"])

    def test_different_tenant_is_rejected_before_checkpoint_read(self) -> None:
        adapter = CandidateAdapterDouble(["tenant-private-candidate"])
        _, _ = self.start(adapter)
        reads_before = self.saver.read_count
        other_context = make_context(
            adapter, tenant_id="tenant-other", run_id="run-test"
        )

        with self.assertRaises(CheckpointOwnerMismatch) as raised:
            self.runner.resume(
                {"approved": True}, context=other_context, thread_id=self.thread_id
            )

        self.assertNotIn("tenant-private-candidate", str(raised.exception))
        self.assertEqual(self.saver.read_count, reads_before)

    def test_different_actor_is_rejected_before_checkpoint_read(self) -> None:
        adapter = CandidateAdapterDouble(["actor-private-candidate"])
        _, _ = self.start(adapter)
        reads_before = self.saver.read_count
        other_context = make_context(adapter, actor_id="actor-other", run_id="run-test")

        with self.assertRaises(CheckpointOwnerMismatch) as raised:
            self.runner.resume(
                {"approved": True}, context=other_context, thread_id=self.thread_id
            )

        self.assertNotIn("actor-private-candidate", str(raised.exception))
        self.assertEqual(self.saver.read_count, reads_before)

    def test_different_run_or_namespace_is_rejected_before_checkpoint_read(self) -> None:
        adapter = CandidateAdapterDouble(["private-candidate"])
        _, context = self.start(adapter)
        reads_before = self.saver.read_count

        with self.assertRaises(CheckpointOwnerMismatch):
            self.runner.resume(
                {"approved": True},
                context=make_context(adapter, run_id="run-other"),
                thread_id=self.thread_id,
            )
        with self.assertRaises(CheckpointOwnerMismatch):
            self.runner.resume(
                {"approved": True},
                context=context,
                thread_id=self.thread_id,
                namespace="other.namespace",
            )

        self.assertEqual(self.saver.read_count, reads_before)

    def test_thread_id_alone_cannot_rebind_existing_checkpoint(self) -> None:
        adapter = CandidateAdapterDouble(["private-candidate"])
        self.start(adapter)
        reads_before = self.saver.read_count

        with self.assertRaises(CheckpointOwnerMismatch) as raised:
            self.runner.start(
                make_input(),
                context=make_context(adapter),
                thread_id=self.thread_id,
            )

        self.assertNotIn("private-candidate", str(raised.exception))
        self.assertEqual(self.saver.read_count, reads_before)

    def test_graph_caps_oversized_adapter_response(self) -> None:
        candidates = [f"candidate-{index}" for index in range(MAX_CANDIDATES + 3)]
        adapter = CandidateAdapterDouble(candidates, ignore_limit=True)

        result, _ = self.start(adapter)

        self.assertEqual(result["status"], "awaiting_review")
        self.assertEqual(len(adapter.calls), 1)
        self.assertEqual(adapter.calls[0][3], MAX_CANDIDATES)
        self.assertEqual(result["candidate_ids"], candidates[:MAX_CANDIDATES])

    def test_owner_context_is_not_checkpoint_state(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        self.start(adapter)
        snapshots = list(
            self.saver.list({"configurable": {"thread_id": self.thread_id}})
        )
        self.assertTrue(snapshots)
        snapshot = snapshots[0]
        checkpoint_state = snapshot.checkpoint["channel_values"]

        self.assertNotIn("tenant_id", checkpoint_state)
        self.assertNotIn("actor_id", checkpoint_state)
        self.assertNotIn("run_id", checkpoint_state)
        self.assertNotIn("token", checkpoint_state)
        self.assertNotIn("actor-test", str(checkpoint_state))

    def test_caller_supplied_identity_and_token_fields_are_stripped(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        state = make_input()
        state.update({
            "tenant_id": "forged-tenant",
            "actor_id": "forged-actor",
            "token": "secret-test-value",
            "claims": [{"candidate_id": "forged", "field": "subject", "value": "Forged"}],
        })

        result, _ = self.start(adapter, state=state)

        self.assertNotIn("tenant_id", result)
        self.assertNotIn("actor_id", result)
        self.assertNotEqual(result.get("explanation", {}).get("claims"), state["claims"])
        self.assertNotIn("secret-test-value", str(result))
        snapshots = list(self.saver.list({"configurable": {"thread_id": self.thread_id}}))
        self.assertNotIn("secret-test-value", str(snapshots))
        self.assertNotIn("Forged", str(snapshots))

    def test_ineligible_owner_evidence_never_reaches_ranker(self) -> None:
        adapter = CandidateAdapterDouble([{"candidate_id": "candidate-1", "eligible": False}])
        ranker = RankingAdapterDouble()
        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["status"], "no_eligible_candidates")
        self.assertEqual(ranker.calls, [])

    def test_duplicate_owner_evidence_fails_closed_before_ranker(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1", "candidate-1"])
        ranker = RankingAdapterDouble()

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["status"], "invalid_evidence")
        self.assertEqual(ranker.calls, [])

    def test_missing_owner_fact_fails_closed_before_ranker(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        adapter.fetch_candidates = lambda *_args, **_kwargs: [{
            "candidate_id": "candidate-1", "owner_id": "actor-test",
            "source_id": "source-test", "eligible": True,
            "subject": "Math", "grade": "Grade 8", "delivery_mode": "ONLINE",
        }]
        ranker = RankingAdapterDouble()

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["status"], "invalid_evidence")
        self.assertEqual(ranker.calls, [])

    def test_cross_owner_evidence_fails_closed_before_ranker(self) -> None:
        adapter = CandidateAdapterDouble([{"candidate_id": "candidate-1", "owner_id": "actor-other"}])
        ranker = RankingAdapterDouble()

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["status"], "invalid_evidence")
        self.assertEqual(ranker.calls, [])

    def test_ranker_and_explanation_output_are_structured_and_verified(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1", "candidate-2"])
        ranker = RankingAdapterDouble()
        explainer = ExplanationAdapterDouble()

        result, _ = self.start(
            adapter, context_fields={"ranker": ranker, "explainer": explainer}
        )

        self.assertEqual(result["status"], "awaiting_review")
        self.assertEqual(result["score_receipt"]["method"], "adapter")
        self.assertEqual(result["score_receipt"]["engine"], "test-double")
        self.assertIs(ranker.authorized, True)
        self.assertEqual(explainer.owner_id, "actor-test")
        self.assertIs(explainer.authorized, True)
        self.assertEqual(result["explanation_receipt"]["method"], "adapter")
        self.assertEqual(
            result["explanation"]["schema_version"],
            "tutornet.ai.recommendation-explanation.v1",
        )
        self.assertEqual(len(ranker.calls), 1)
        self.assertEqual(len(explainer.calls), 1)

    def test_frozen_t13_callable_receives_trusted_owner_and_exact_evidence(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1", "candidate-2"])
        t13_call: dict[str, Any] = {}

        def synthetic_embed(batch):
            t13_call["batch"] = batch
            return [[1.0] + [0.0] * 383 for _ in batch]

        def rank_owner_candidates(*, owner_id, authorized, query, candidates, embed):
            t13_call.update(owner_id=owner_id, authorized=authorized, query=query, candidates=candidates)
            embed((("QUERY", query), *(('PASSAGE', candidate.passage) for candidate in candidates)))
            return {
                "modelId": "intfloat/multilingual-e5-small",
                "revision": "fd1525a9fd15316a2d503bf26ab031a61d056e98",
                "availability": "AVAILABLE",
                "baselineCandidateIds": [candidate.candidate_id for candidate in candidates],
                "ranked": [
                    {"candidateId": "candidate-1", "cosine": 1.0},
                    {"candidateId": "candidate-2", "cosine": 0.5},
                ],
            }

        ranker = T13RankingAdapter(
            rank_owner_candidates=rank_owner_candidates,
            owner_candidate_type=SyntheticT13OwnerCandidate,
            embed=synthetic_embed,
        )

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(t13_call["owner_id"], "actor-test")
        self.assertIs(t13_call["authorized"], True)
        self.assertEqual(t13_call["query"], "Math tutor")
        self.assertEqual(
            [(item.candidate_id, item.owner_id, item.eligible) for item in t13_call["candidates"]],
            [("candidate-1", "actor-test", True), ("candidate-2", "actor-test", True)],
        )
        self.assertEqual(len(t13_call["batch"]), 3)
        self.assertEqual(result["score_receipt"]["model_id"], "intfloat/multilingual-e5-small")
        self.assertEqual(result["score_receipt"]["revision"], "fd1525a9fd15316a2d503bf26ab031a61d056e98")
        self.assertEqual(result["score_receipt"]["method"], "adapter")

    def test_t13_model_identity_mismatch_uses_invalid_output_fallback(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])

        def rank_owner_candidates(*, owner_id, authorized, query, candidates, embed):
            embed((("QUERY", query), *(('PASSAGE', candidate.passage) for candidate in candidates)))
            return {
                "modelId": "untrusted-other-model",
                "revision": "untrusted-revision",
                "availability": "AVAILABLE",
                "baselineCandidateIds": [candidate.candidate_id for candidate in candidates],
                "ranked": [{"candidateId": "candidate-1", "cosine": 1.0}],
            }

        ranker = T13RankingAdapter(
            rank_owner_candidates=rank_owner_candidates,
            owner_candidate_type=SyntheticT13OwnerCandidate,
            embed=lambda batch: [[1.0] + [0.0] * 383 for _ in batch],
        )
        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["score_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["score_receipt"]["fallback_reason"], "INVALID_OUTPUT")

    def test_t13_candidate_bound_uses_labeled_rule_fallback_without_partial_rank(self) -> None:
        adapter = CandidateAdapterDouble(
            [f"candidate-{index}" for index in range(17)], ignore_limit=True
        )
        rank_calls = []

        def rank_owner_candidates(**kwargs):
            rank_calls.append(kwargs)
            raise AssertionError("T13 max candidate bound should be checked first")

        ranker = T13RankingAdapter(
            rank_owner_candidates=rank_owner_candidates,
            owner_candidate_type=SyntheticT13OwnerCandidate,
            embed=lambda _batch: self.fail("encoder must not run for over-bound input"),
        )

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["score_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["score_receipt"]["fallback_reason"], "UNAVAILABLE")
        self.assertEqual(len(result["candidate_ids"]), 17)
        self.assertEqual(rank_calls, [])

    def test_timeout_fallback_is_labeled_and_matching_owner_can_recover(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-z", "candidate-a"])
        ranker = RankingAdapterDouble(error=TimeoutError("private"))
        explainer = ExplanationAdapterDouble(error=TimeoutError("private"))

        result, context = self.start(
            adapter, context_fields={"ranker": ranker, "explainer": explainer}
        )
        self.assertEqual(result["score_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["score_receipt"]["fallback_reason"], "TIMEOUT")
        self.assertEqual(result["ranked_candidate_ids"], ["candidate-a", "candidate-z"])
        self.assertEqual(result["explanation"]["fallback"]["reason"], "TIMEOUT")
        self.assertEqual(result["explanation_receipt"]["method"], "rule_fallback")

        resumed = self.runner.resume(
            {"approved": True}, context=context, thread_id=self.thread_id
        )

        self.assertEqual(resumed["status"], "approved")

    def test_unverified_explanation_uses_labeled_fallback(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        ranker = RankingAdapterDouble()
        explainer = ExplanationAdapterDouble(invalid=True)

        result, _ = self.start(
            adapter, context_fields={"ranker": ranker, "explainer": explainer}
        )

        self.assertTrue(result["explanation"]["fallback"]["used"])
        self.assertEqual(result["explanation"]["fallback"]["reason"], "INVALID_OUTPUT")

    def test_partial_explanation_uses_labeled_fallback(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        explainer = ExplanationAdapterDouble(fields=("subject",))

        result, _ = self.start(adapter, context_fields={"explainer": explainer})

        self.assertTrue(result["explanation"]["fallback"]["used"])
        self.assertEqual(result["explanation"]["fallback"]["reason"], "INVALID_OUTPUT")

    def test_non_string_explanation_candidate_id_uses_grounded_fallback(self) -> None:
        class MalformedExplanationAdapter(ExplanationAdapterDouble):
            def explain(self, **kwargs):
                result = super().explain(**kwargs)
                result["claims"][0]["candidate_id"] = ["candidate-1"]
                return result

        adapter = CandidateAdapterDouble(["candidate-1"])
        result, _ = self.start(adapter, context_fields={"explainer": MalformedExplanationAdapter()})

        self.assertEqual(result["explanation_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["explanation"]["fallback"]["reason"], "INVALID_OUTPUT")
        self.assertEqual(
            [(claim["candidate_id"], claim["field"]) for claim in result["explanation"]["claims"]],
            [("candidate-1", field) for field in ("subject", "grade", "delivery_mode")],
        )

    def test_unverified_scores_use_labeled_rule_fallback(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        ranker = RankingAdapterDouble()
        ranker.rank = lambda **_kwargs: {
            "engine": "test-double", "ranked": [{"candidate_id": "foreign", "score": 0.99}],
        }

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["score_receipt"]["method"], "rule_fallback")
        self.assertEqual(result["score_receipt"]["fallback_reason"], "INVALID_OUTPUT")

    def test_oversized_rank_score_uses_deterministic_fallback_for_all_candidates(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-z", "candidate-a"])
        ranker = RankingAdapterDouble()
        ranker.rank = lambda **_kwargs: {
            "engine": "test-double",
            "ranked": [
                {"candidate_id": "candidate-z", "score": 0.9},
                {"candidate_id": "candidate-a", "score": 10**400},
            ],
        }

        result, _ = self.start(adapter, context_fields={"ranker": ranker})

        self.assertEqual(result["ranked_candidate_ids"], ["candidate-a", "candidate-z"])
        self.assertEqual(result["scores"], [
            {"candidate_id": "candidate-a", "score": None},
            {"candidate_id": "candidate-z", "score": None},
        ])
        self.assertEqual(result["score_receipt"], {
            "method": "rule_fallback", "engine": "rule-v1", "fallback_reason": "INVALID_OUTPUT",
        })

    def test_stale_decision_is_rejected_before_checkpoint_read(self) -> None:
        adapter = CandidateAdapterDouble(["candidate-1"])
        _, context = self.start(adapter)
        self.runner.resume(
            {"approved": True}, context=context, thread_id=self.thread_id
        )
        reads_after_resume = self.saver.read_count

        with self.assertRaises(CheckpointOwnerMismatch):
            self.runner.resume(
                {"approved": False}, context=context, thread_id=self.thread_id
            )

        self.assertEqual(self.saver.read_count, reads_after_resume)


if __name__ == "__main__":
    unittest.main()
