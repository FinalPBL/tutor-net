"""Run the local LangGraph ranking boundary without exposing evidence text."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

scripts = Path(__file__).resolve().parents[1]
# Both script directories have a smoke module. Ranking imports the T13 one.
sys.path[:0] = [str(scripts / "ai-model-smoke"), str(scripts / "ai-langgraph-smoke")]

from graph import (
    AdapterUnavailable,
    GraphContext,
    OwnerEvidence,
    RecommendationState,
    T13RankingAdapter,
    build_graph,
)
from ranking import OwnerCandidate, rank_owner_candidates
from smoke import SYNTHETIC_SAMPLES, SmokeError, load_e5_encoder


def run_local_e5_graph(
    *, state: RecommendationState, context: GraphContext, artifact_dir: Path | None = None
) -> dict[str, object]:
    """Use caller-authenticated context and trusted retrieval with a fresh graph per run."""
    error_code = None
    ranker = None
    if artifact_dir is not None:
        def rank_locally(**request):
            nonlocal error_code
            try:
                return rank_owner_candidates(**request)
            except SmokeError as exc:
                error_code = exc.code
            except OSError:
                error_code = "LOCAL_MODEL_IO_ERROR"
            raise AdapterUnavailable("local E5 ranking unavailable")

        ranker = T13RankingAdapter(
            rank_owner_candidates=rank_locally,
            owner_candidate_type=OwnerCandidate,
            embed=lambda batch: load_e5_encoder(artifact_dir).embed(batch),
        )

    snapshot = build_graph().start(
        state, context={**context, "ranker": ranker, "explainer": None}, thread_id="local-e5"
    )
    score = snapshot.get("score_receipt", {})
    if not score:
        e5_status = "NOT_RUN"
    elif artifact_dir is None:
        e5_status = "UNCONFIGURED"
    elif score.get("engine") == "t13-owner-ranking":
        e5_status = "EXECUTED"
    else:
        e5_status = "FALLBACK"
    return {
        "graph_status": snapshot.get("status"),
        "e5_status": e5_status,
        "e5_error_code": error_code,
        "score_method": score.get("method"),
        "score_fallback_reason": score.get("fallback_reason"),
        "model_id": score.get("model_id"),
        "model_revision": score.get("revision"),
        "ranked_candidate_ids": snapshot.get("ranked_candidate_ids", []),
        "qwen_inference": "NOT_RUN",
    }


class SyntheticRankingFacts:
    """The existing T13 relevance passages in a synthetic eligible candidate set."""

    def fetch_candidates(self, tenant_id, actor_id, source_id, *, limit) -> list[OwnerEvidence]:
        texts = {name: text for name, _, text in SYNTHETIC_SAMPLES}
        return [
            OwnerEvidence(
                candidate_id=f"fixture-{label}", owner_id=actor_id, source_id=source_id, eligible=True,
                passage=texts[f"passage_{label}"], subject="mathematics", grade="10", delivery_mode="ONLINE",
            )
            for label in ("negative", "positive")
        ][:limit]


def main() -> int:
    parser = argparse.ArgumentParser(description="Run pinned E5 ranking inside LangGraph on synthetic inputs.")
    parser.add_argument("--artifact-dir", type=Path, help="Previously admitted local E5 artifact directory")
    args = parser.parse_args()
    texts = {name: text for name, _, text in SYNTHETIC_SAMPLES}
    result = run_local_e5_graph(
        state={"actor_type": "learner", "source_id": "fixture-source", "query": texts["query_diacritic"]},
        context={
            "tenant_id": "fixture-tenant", "actor_id": "fixture-owner", "run_id": "fixture-run",
            "adapter": SyntheticRankingFacts(), "ranker": None, "explainer": None,
        },
        artifact_dir=args.artifact_dir,
    )
    print(json.dumps({"scope": "synthetic-only-local-cpu", **result}, sort_keys=True))
    ranked_as_expected = result["ranked_candidate_ids"] == ["fixture-positive", "fixture-negative"]
    return 0 if result["e5_status"] == "EXECUTED" and ranked_as_expected else 1


if __name__ == "__main__":
    raise SystemExit(main())
