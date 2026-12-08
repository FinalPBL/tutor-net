"""Run the explicitly synthetic LangGraph harness and print its sanitized receipt."""

from __future__ import annotations

import json

from graph import GraphContext
from harness import run_harness


class CandidateAdapterDouble:
    def fetch_candidates(
        self, tenant_id: str, actor_id: str, source_id: str, *, limit: int
    ) -> list[dict[str, object]]:
        del tenant_id
        return [
            {
                "candidate_id": "fixture-candidate-1",
                "owner_id": actor_id,
                "source_id": source_id,
                "eligible": True,
                "passage": "Math tutoring for Grade 8",
                "subject": "Math",
                "grade": "Grade 8",
                "delivery_mode": "ONLINE",
            }
        ][:limit]


def main() -> None:
    context: GraphContext = {
        "tenant_id": "smoke-tenant",
        "actor_id": "smoke-actor",
        "run_id": "smoke-run",
        "adapter": CandidateAdapterDouble(),
        "ranker": None,
        "explainer": None,
    }
    result = run_harness(
        state={
            "actor_type": "learner",
            "source_id": "fixture-source",
            "query": "Math tutor",
        },
        context=context,
        thread_id="ai-langgraph-smoke",
    )
    print(json.dumps(result["receipt"], sort_keys=True, indent=2))
    print("receipt_kind=SYNTHETIC_FIXTURE graph_engine=REAL_LANGGRAPH actual_inference=NOT_RUN")


if __name__ == "__main__":
    main()
