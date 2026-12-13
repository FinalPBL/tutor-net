"""Run the actual LangGraph smoke and emit an explicitly non-inference receipt."""

from __future__ import annotations

from importlib.metadata import version
from typing import Any

from langgraph.checkpoint.memory import InMemorySaver

from graph import (
    DEFAULT_NAMESPACE,
    GraphContext,
    InMemoryCheckpointOwners,
    RecommendationState,
    build_graph,
)


def run_harness(
    *,
    state: RecommendationState,
    context: GraphContext,
    thread_id: str,
    decision: dict[str, object] | None = None,
    namespace: str = DEFAULT_NAMESPACE,
) -> dict[str, Any]:
    """Execute the real engine with injected adapters; never claims real inference."""
    runner = build_graph(
        checkpointer=InMemorySaver(), owner_registry=InMemoryCheckpointOwners()
    )
    paused = runner.start(
        state, context=context, thread_id=thread_id, namespace=namespace
    )
    resumed = None
    if paused.get("status") == "awaiting_review":
        resumed = runner.resume(
            {"approved": True} if decision is None else decision,
            context=context,
            thread_id=thread_id,
            namespace=namespace,
        )
    receipt = {
        "schema": "tutornet.ai-langgraph-run-receipt.v1",
        "langgraph_version": version("langgraph"),
        "graph_execution": "REAL_LANGGRAPH",
        "checkpoint_backend": "InMemorySaver",
        "adapter_execution": "INJECTED_CALLABLES",
        "actual_inference": "NOT_ASSERTED",
        "paused_status": paused.get("status"),
        "resumed_status": None if resumed is None else resumed.get("status"),
        "candidate_count": len(paused.get("candidate_ids", [])),
        "score_method": paused.get("score_receipt", {}).get("method"),
        "score_fallback_reason": paused.get("score_receipt", {}).get("fallback_reason"),
        "explanation_method": paused.get("explanation_receipt", {}).get("method"),
        "explanation_fallback_reason": paused.get("explanation", {}).get("fallback", {}).get("reason"),
    }
    return {"paused": paused, "resumed": resumed, "receipt": receipt}
