"""Offline owner-scoped LangGraph boundary for later reviewed AI adapters."""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
from threading import Lock
from typing import Literal, Protocol, TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import END, START, StateGraph
from langgraph.runtime import Runtime
from langgraph.types import Command, interrupt

MAX_CANDIDATES = 20
DEFAULT_NAMESPACE = "tutornet.ai.recommendation.v1"
EXPLANATION_SCHEMA = "tutornet.ai.recommendation-explanation.v1"
T13_MODEL_ID = "intfloat/multilingual-e5-small"
T13_MODEL_REVISION = "fd1525a9fd15316a2d503bf26ab031a61d056e98"
ActorType = Literal["learner", "tutor"]
EvidenceField = Literal["subject", "grade", "delivery_mode"]
Status = Literal[
    "valid_actor", "invalid_actor", "source_ready", "missing_source",
    "adapter_unavailable", "fetched", "no_candidates", "no_eligible_candidates",
    "invalid_evidence", "eligible", "scored", "awaiting_review", "approved", "rejected",
]


class OwnerEvidence(TypedDict):
    """Synthetic authorized owner facts returned by the injected retrieval adapter."""

    candidate_id: str
    owner_id: str
    source_id: str
    eligible: bool
    passage: str
    subject: str
    grade: str
    delivery_mode: str


class EligibleCandidate(TypedDict):
    """Minimal owner-authorized facts safe to place in checkpoint state."""

    candidate_id: str
    passage: str
    subject: str
    grade: str
    delivery_mode: str


class Score(TypedDict):
    candidate_id: str
    score: float


class RankingAdapter(Protocol):
    """Private callable seam; production wiring waits for the T13 API to freeze."""

    def rank(
        self, *, owner_id: str, authorized: bool, query: str,
        candidates: list[EligibleCandidate]
    ) -> dict[str, object]: ...


class ExplanationAdapter(Protocol):
    """Private callable seam; no provider or local model is started by this graph."""

    def explain(
        self,
        *,
        owner_id: str,
        authorized: bool,
        evidence: list[EligibleCandidate],
        ranked_candidate_ids: list[str],
    ) -> dict[str, object]: ...


class InvalidAdapterOutput(Exception):
    """Sanitized, fail-closed rejection of a malformed or ungrounded adapter result."""

    def __init__(self) -> None:
        super().__init__("invalid explanation adapter output")


class ExplanationFallback(Exception):
    """Request the graph's existing deterministic fallback with a bounded reason."""

    def __init__(self, reason: Literal["UNAVAILABLE", "TIMEOUT", "INVALID_OUTPUT"]) -> None:
        super().__init__(reason)
        self.reason = reason


_T14_CODE_FIELD = {
    "SUBJECT": "subject",
    "GRADE": "grade",
    "DELIVERY_MODE": "delivery_mode",
}
_T14_FIELD = {"subject": "subject", "grade": "grade", "delivery_mode": "deliveryMode"}
_T14_FIXED_EVIDENCE_FIELDS = {"e1": "subject", "e2": "grade", "e3": "delivery_mode"}
_REQUIRED_T15_CANDIDATE_FIELDS = ("subject", "grade", "delivery_mode")


def map_t14_result_to_t15(
    *,
    result: object,
    t14_evidence: object,
    evidence_bindings: dict[str, dict[str, str]],
    candidates: list[EligibleCandidate],
    ranked_candidate_ids: list[str],
    owner_id: str,
    authorized: bool,
    validate_result: Callable[[object, object], dict[str, object]],
) -> dict[str, object]:
    """Map T14 facts with complete required T15 core-field coverage per ranked candidate."""
    if authorized is not True or not _valid_text(owner_id, 128):
        raise InvalidAdapterOutput()
    if (
        not isinstance(candidates, list)
        or not 1 <= len(candidates) <= MAX_CANDIDATES
        or not isinstance(evidence_bindings, dict)
    ):
        raise InvalidAdapterOutput()
    candidate_by_id: dict[str, EligibleCandidate] = {}
    for item in candidates:
        if (
            not isinstance(item, dict)
            or not _valid_text(item.get("candidate_id"), 128)
            or any(not _valid_text(item.get(field), 120) for field in _T14_CODE_FIELD.values())
            or item["candidate_id"] in candidate_by_id
        ):
            raise InvalidAdapterOutput()
        candidate_by_id[item["candidate_id"]] = item
    if (
        not isinstance(ranked_candidate_ids, list)
        or not ranked_candidate_ids
        or any(not _valid_text(candidate_id, 128) for candidate_id in ranked_candidate_ids)
        or len(set(ranked_candidate_ids)) != len(ranked_candidate_ids)
        or not set(ranked_candidate_ids) <= set(candidate_by_id)
    ):
        raise InvalidAdapterOutput()
    try:
        validated = validate_result(result, t14_evidence)
    except Exception:
        raise InvalidAdapterOutput() from None
    if (
        not isinstance(validated, dict)
        or validated.get("schemaVersion") != "tutornet.ai-llm-explanation.v1"
        or not isinstance(validated.get("claims"), list)
        or len(validated["claims"]) > MAX_CANDIDATES * 3
    ):
        raise InvalidAdapterOutput()
    fallback = validated.get("fallback")
    if isinstance(fallback, dict) and fallback.get("used") is True:
        mapped_reason = {
            "INVALID_OUTPUT": "INVALID_OUTPUT",
            "PROVIDER_UNAVAILABLE": "UNAVAILABLE",
            "DEADLINE_EXCEEDED": "TIMEOUT",
        }.get(fallback.get("reason"))
        if mapped_reason is None or fallback.get("generator") != "deterministic-v1":
            raise InvalidAdapterOutput()
        raise ExplanationFallback(mapped_reason)  # preserve T15's existing fallback policy
    if fallback != {"used": False, "reason": None, "generator": None}:
        raise InvalidAdapterOutput()

    evidence_document = t14_evidence
    if (
        not isinstance(evidence_document, dict)
        or not isinstance(evidence_document.get("evidence"), list)
        or len(evidence_document["evidence"]) > MAX_CANDIDATES * 3
    ):
        raise InvalidAdapterOutput()
    t14_by_id: dict[str, dict[str, object]] = {}
    for record in evidence_document["evidence"]:
        if (
            not isinstance(record, dict)
            or not _valid_text(record.get("id"), 80)
            or record["id"] in t14_by_id
        ):
            raise InvalidAdapterOutput()
        t14_by_id[record["id"]] = record
    if (
        any(not isinstance(key, str) for key in evidence_bindings)
        or set(evidence_bindings) != set(t14_by_id)
    ):
        raise InvalidAdapterOutput()
    fixed_ids = bool(t14_by_id) and set(t14_by_id) <= set(_T14_FIXED_EVIDENCE_FIELDS)
    if fixed_ids and len(ranked_candidate_ids) != 1:
        raise InvalidAdapterOutput()
    for evidence_id, binding in evidence_bindings.items():
        record = t14_by_id[evidence_id]
        stable_id_matches = (
            isinstance(binding, dict)
            and evidence_id == f"{binding.get('candidate_id')}:{binding.get('field')}"
        )
        fixed_id_matches = (
            fixed_ids
            and isinstance(binding, dict)
            and _T14_FIXED_EVIDENCE_FIELDS.get(evidence_id) == binding.get("field")
            and binding.get("candidate_id") == ranked_candidate_ids[0]
        )
        if (
            not isinstance(binding, dict)
            or set(binding) != {"candidate_id", "owner_id", "field"}
            or not isinstance(binding.get("candidate_id"), str)
            or not isinstance(binding.get("owner_id"), str)
            or not isinstance(binding.get("field"), str)
            or binding.get("owner_id") != owner_id
            or binding.get("candidate_id") not in candidate_by_id
            or binding.get("field") not in _T14_FIELD
            or not (stable_id_matches or fixed_id_matches)
            or not _valid_text(evidence_id, 80)
            or record.get("field") != _T14_FIELD.get(binding.get("field"))
            or record.get("value") != candidate_by_id[binding["candidate_id"]].get(binding["field"])
        ):
            raise InvalidAdapterOutput()

    required_coverage = {
        (candidate_id, field)
        for candidate_id in ranked_candidate_ids
        for field in _REQUIRED_T15_CANDIDATE_FIELDS
    }
    bound_coverage = {
        (binding["candidate_id"], binding["field"])
        for binding in evidence_bindings.values()
    }
    if not required_coverage <= bound_coverage:
        raise InvalidAdapterOutput()

    ranked = set(ranked_candidate_ids)
    mapped_claims: list[dict[str, str]] = []
    seen: set[tuple[str, str, str]] = set()
    for claim in validated["claims"]:
        if not isinstance(claim, dict):
            raise InvalidAdapterOutput()
        field = _T14_CODE_FIELD.get(claim.get("code"))
        refs = claim.get("evidenceRefs")
        value = claim.get("value")
        if (
            field is None or not isinstance(refs, list) or not refs
            or any(not _valid_text(ref, 80) for ref in refs)
            or not _valid_text(value, 120)
        ):
            raise InvalidAdapterOutput()
        bindings = [evidence_bindings.get(ref) for ref in refs]
        if any(binding is None for binding in bindings):
            raise InvalidAdapterOutput()
        identities = {
            (binding["candidate_id"], binding["field"])
            for binding in bindings
            if isinstance(binding, dict)
            and isinstance(binding.get("candidate_id"), str)
            and isinstance(binding.get("field"), str)
        }
        if len(identities) != 1 or len(bindings) != len(refs):
            raise InvalidAdapterOutput()
        candidate_id, bound_field = next(iter(identities))
        candidate = candidate_by_id[candidate_id]
        if (
            candidate_id not in ranked
            or bound_field != field
            or candidate.get(field) != value
            or any(t14_by_id[ref].get("value") != value for ref in refs)
        ):
            raise InvalidAdapterOutput()
        key = (candidate_id, field, value)
        if key in seen:
            raise InvalidAdapterOutput()
        seen.add(key)
        mapped_claims.append({
            "candidate_id": candidate_id,
            "field": field,
            "value": value,
            "evidence_ref": f"{candidate_id}:{field}",
        })
    if not mapped_claims:
        raise InvalidAdapterOutput()
    mapped_coverage = {(item["candidate_id"], item["field"]) for item in mapped_claims}
    if mapped_coverage != required_coverage or len(mapped_claims) != len(required_coverage):
        raise InvalidAdapterOutput()
    rank_order = {candidate_id: index for index, candidate_id in enumerate(ranked_candidate_ids)}
    field_order = {field: index for index, field in enumerate(_REQUIRED_T15_CANDIDATE_FIELDS)}
    mapped_claims.sort(key=lambda item: (rank_order[item["candidate_id"]], field_order[item["field"]], item["value"]))
    return {
        "schema_version": EXPLANATION_SCHEMA,
        "claims": mapped_claims,
        "fallback": {"used": False, "reason": None, "generator": None},
    }


class CandidateAdapter(Protocol):
    """Injected owner-scoped retrieval; its authorization must use trusted context."""

    def fetch_candidates(
        self, tenant_id: str, actor_id: str, source_id: str, *, limit: int
    ) -> list[OwnerEvidence]: ...


class T13RankingAdapter:
    """Thin private bridge to the frozen T13 callable; encoder loading is caller-owned."""

    MAX_T13_CANDIDATES = 16

    def __init__(
        self,
        *,
        rank_owner_candidates: Callable[..., dict[str, object]],
        owner_candidate_type: Callable[[str, str, str, bool], object],
        embed: Callable[..., object],
    ) -> None:
        self.__rank_owner_candidates = rank_owner_candidates
        self.__owner_candidate_type = owner_candidate_type
        self.__embed = embed

    def rank(
        self,
        *,
        owner_id: str,
        authorized: bool,
        query: str,
        candidates: list[EligibleCandidate],
    ) -> dict[str, object]:
        if authorized is not True or not 1 <= len(candidates) <= self.MAX_T13_CANDIDATES:
            raise AdapterUnavailable("T13 ranking boundary unavailable for this request")
        t13_candidates = [
            self.__owner_candidate_type(
                item["candidate_id"], owner_id, item["passage"], True
            )
            for item in candidates
        ]
        return self.__rank_owner_candidates(
            owner_id=owner_id,
            authorized=authorized,
            query=query,
            candidates=t13_candidates,
            embed=self.__embed,
        )


class GraphContext(TypedDict):
    """Trusted runtime context; built from authenticated context by a future caller."""

    tenant_id: str
    actor_id: str
    run_id: str
    adapter: CandidateAdapter | None
    ranker: RankingAdapter | None
    explainer: ExplanationAdapter | None


class RecommendationState(TypedDict, total=False):
    """Checkpoint data excludes tenant, actor, run, token and adapter objects."""

    actor_type: str
    source_id: str | None
    query: str | None
    status: Status
    evidence: list[EligibleCandidate]
    candidate_ids: list[str]
    ranked_candidate_ids: list[str]
    scores: list[Score]
    score_receipt: dict[str, object]
    explanation: dict[str, object]
    explanation_receipt: dict[str, object]


class AdapterUnavailable(Exception):
    """Expected, bounded adapter failure eligible for an explicit fallback."""


class CheckpointOwnerMismatch(Exception):
    """Sanitized error raised before reading or exposing another owner's state."""

    def __init__(self) -> None:
        super().__init__("checkpoint ownership mismatch")


@dataclass(frozen=True)
class CheckpointOwner:
    tenant_id: str
    actor_id: str
    run_id: str
    thread_id: str
    namespace: str


class CheckpointOwnerRegistry(Protocol):
    """Owner index checked before LangGraph can load or return checkpoint state."""

    def bind_new(self, owner: CheckpointOwner) -> None: ...

    def consume_resume(self, owner: CheckpointOwner) -> None: ...


class InMemoryCheckpointOwners:
    """Process-local smoke registry; not a production authorization store."""

    def __init__(self) -> None:
        self._owners_by_thread: dict[str, CheckpointOwner] = {}
        self._resumed: set[tuple[str, str]] = set()
        self._lock = Lock()

    def bind_new(self, owner: CheckpointOwner) -> None:
        with self._lock:
            if owner.thread_id in self._owners_by_thread:
                raise CheckpointOwnerMismatch()
            self._owners_by_thread[owner.thread_id] = owner

    def consume_resume(self, owner: CheckpointOwner) -> None:
        key = (owner.thread_id, owner.namespace)
        with self._lock:
            if self._owners_by_thread.get(owner.thread_id) != owner or key in self._resumed:
                raise CheckpointOwnerMismatch()
            self._resumed.add(key)


def _make_owner(context: GraphContext, thread_id: str, namespace: str) -> CheckpointOwner:
    values = (context.get("tenant_id"), context.get("actor_id"), context.get("run_id"))
    if not isinstance(thread_id, str) or not thread_id.strip():
        raise CheckpointOwnerMismatch()
    if not isinstance(namespace, str) or not namespace.strip():
        raise CheckpointOwnerMismatch()
    if any(not isinstance(value, str) or not value.strip() for value in values):
        raise CheckpointOwnerMismatch()
    return CheckpointOwner(*values, thread_id=thread_id, namespace=namespace)


class OwnedGraphRunner:
    """Invoke facade that authorizes checkpoint ownership before graph use."""

    def __init__(self, graph, owner_registry: CheckpointOwnerRegistry) -> None:
        self.__graph = graph
        self.__owner_registry = owner_registry

    def start(
        self,
        state: RecommendationState,
        *,
        context: GraphContext,
        thread_id: str,
        namespace: str = DEFAULT_NAMESPACE,
    ) -> RecommendationState:
        owner = _make_owner(context, thread_id, namespace)
        self.__owner_registry.bind_new(owner)
        allowed_input = ("actor_type", "source_id", "query")
        safe_state = {key: state[key] for key in allowed_input if key in state}
        return self.__graph.invoke(
            safe_state,
            config={"configurable": {"thread_id": thread_id, "checkpoint_ns": namespace}},
            context=context,
        )

    def resume(
        self,
        decision: dict[str, object],
        *,
        context: GraphContext,
        thread_id: str,
        namespace: str = DEFAULT_NAMESPACE,
    ) -> RecommendationState:
        owner = _make_owner(context, thread_id, namespace)
        self.__owner_registry.consume_resume(owner)
        return self.__graph.invoke(
            Command(resume=decision),
            config={"configurable": {"thread_id": thread_id, "checkpoint_ns": namespace}},
            context=context,
        )


def _valid_text(value: object, limit: int) -> bool:
    return isinstance(value, str) and 0 < len(value.strip()) <= limit and value == value.strip()


def _validate_actor(state: RecommendationState, runtime: Runtime[GraphContext]) -> dict[str, Status]:
    context = runtime.context
    valid_actor_types: tuple[ActorType, ...] = ("learner", "tutor")
    valid_context = all(_valid_text(context.get(key), 128) for key in ("tenant_id", "actor_id", "run_id"))
    return {"status": "valid_actor" if state.get("actor_type") in valid_actor_types and valid_context else "invalid_actor"}


def _route_actor(state: RecommendationState) -> Literal["source", "stop"]:
    return "source" if state.get("status") == "valid_actor" else "stop"


def _validate_source(state: RecommendationState) -> dict[str, Status]:
    source_id = state.get("source_id")
    query = state.get("query")
    if not _valid_text(source_id, 128) or not _valid_text(query, 2000):
        return {"status": "missing_source"}
    return {"status": "source_ready"}


def _route_source(state: RecommendationState) -> Literal["fetch", "stop"]:
    return "fetch" if state.get("status") == "source_ready" else "stop"


def _fetch_candidates(state: RecommendationState, runtime: Runtime[GraphContext]) -> dict[str, object]:
    adapter = runtime.context.get("adapter")
    if adapter is None:
        return {"status": "adapter_unavailable", "evidence": [], "candidate_ids": []}
    try:
        records = adapter.fetch_candidates(
            runtime.context["tenant_id"], runtime.context["actor_id"], state["source_id"],
            limit=MAX_CANDIDATES,
        )
    except (AdapterUnavailable, TimeoutError):
        return {"status": "adapter_unavailable", "evidence": [], "candidate_ids": []}
    if not isinstance(records, list):
        return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
    bounded = records[:MAX_CANDIDATES]
    if not bounded:
        return {"status": "no_candidates", "evidence": [], "candidate_ids": []}
    safe: list[EligibleCandidate] = []
    seen: set[str] = set()
    for record in bounded:
        required = ("candidate_id", "owner_id", "source_id", "eligible", "passage", "subject", "grade", "delivery_mode")
        if not isinstance(record, dict) or any(key not in record for key in required):
            return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
        candidate_id = record["candidate_id"]
        if (
            not _valid_text(candidate_id, 128) or candidate_id in seen
            or record["owner_id"] != runtime.context["actor_id"]
            or record["source_id"] != state.get("source_id")
            or type(record["eligible"]) is not bool
            or not _valid_text(record["passage"], 2000)
            or any(not _valid_text(record[field], 120) for field in ("subject", "grade", "delivery_mode"))
        ):
            return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
        seen.add(candidate_id)
        if record["eligible"]:
            safe.append({
                "candidate_id": candidate_id,
                "passage": record["passage"],
                "subject": record["subject"],
                "grade": record["grade"],
                "delivery_mode": record["delivery_mode"],
            })
    if not safe:
        return {"status": "no_eligible_candidates", "evidence": [], "candidate_ids": []}
    return {"status": "fetched", "evidence": safe, "candidate_ids": [item["candidate_id"] for item in safe]}


def _validate_eligibility(
    state: RecommendationState, runtime: Runtime[GraphContext]
) -> dict[str, object]:
    if state.get("status") != "fetched":
        return {}
    records = state.get("evidence")
    if not isinstance(records, list):
        return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
    if not records:
        return {"status": "no_candidates", "evidence": [], "candidate_ids": []}
    safe: list[EligibleCandidate] = []
    seen: set[str] = set()
    for record in records:
        required = ("candidate_id", "passage", "subject", "grade", "delivery_mode")
        if not isinstance(record, dict) or any(key not in record for key in required):
            return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
        candidate_id = record["candidate_id"]
        if (
            not _valid_text(candidate_id, 128) or candidate_id in seen
            or not _valid_text(record["passage"], 2000)
            or any(not _valid_text(record[field], 120) for field in ("subject", "grade", "delivery_mode"))
        ):
            return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
        seen.add(candidate_id)
        if set(record) != set(required):
            return {"status": "invalid_evidence", "evidence": [], "candidate_ids": []}
        safe.append({
            "candidate_id": candidate_id,
            "passage": record["passage"],
            "subject": record["subject"],
            "grade": record["grade"],
            "delivery_mode": record["delivery_mode"],
        })
    if not safe:
        return {"status": "no_eligible_candidates", "evidence": [], "candidate_ids": []}
    return {"status": "eligible", "evidence": safe, "candidate_ids": [item["candidate_id"] for item in safe]}


def _route_eligibility(state: RecommendationState) -> Literal["score", "stop"]:
    return "score" if state.get("status") == "eligible" else "stop"


def _rule_scores(evidence: list[EligibleCandidate], reason: str) -> dict[str, object]:
    ids = sorted(item["candidate_id"] for item in evidence)
    return {
        "ranked_candidate_ids": ids,
        "scores": [{"candidate_id": candidate_id, "score": None} for candidate_id in ids],
        "score_receipt": {"method": "rule_fallback", "engine": "rule-v1", "fallback_reason": reason},
    }


def _verify_ranked(
    result: object, evidence: list[EligibleCandidate]
) -> tuple[list[Score], dict[str, object]] | None:
    if not isinstance(result, dict) or not isinstance(result.get("ranked"), list):
        return None
    ids = [item["candidate_id"] for item in evidence]
    t13_keys = {"modelId", "revision", "availability", "baselineCandidateIds", "ranked"}
    if set(result) == t13_keys:
        if (
            result["availability"] != "AVAILABLE"
            or result["baselineCandidateIds"] != ids
            or result["modelId"] != T13_MODEL_ID
            or result["revision"] != T13_MODEL_REVISION
        ):
            return None
        rows = [
            {"candidate_id": row.get("candidateId"), "score": row.get("cosine")}
            if isinstance(row, dict) and set(row) == {"candidateId", "cosine"}
            else row
            for row in result["ranked"]
        ]
        receipt = {
            "engine": "t13-owner-ranking",
            "model_id": result["modelId"],
            "revision": result["revision"],
            "availability": result["availability"],
        }
    elif set(result) == {"engine", "ranked"} and _valid_text(result["engine"], 80):
        rows = result["ranked"]
        receipt = {"engine": result["engine"]}
    else:
        return None
    if len(rows) != len(ids):
        return None
    verified: list[Score] = []
    seen: set[str] = set()
    for row in rows:
        if not isinstance(row, dict) or set(row) != {"candidate_id", "score"}:
            return None
        candidate_id, score = row["candidate_id"], row["score"]
        if (
            candidate_id not in ids
            or candidate_id in seen
            or type(score) not in (int, float)
            or not -1 <= score <= 1
        ):
            return None
        seen.add(candidate_id)
        verified.append({"candidate_id": candidate_id, "score": float(score)})
    if seen != set(ids):
        return None
    return verified, receipt


def _score_candidates(state: RecommendationState, runtime: Runtime[GraphContext]) -> dict[str, object]:
    evidence = state["evidence"]
    ranker = runtime.context.get("ranker")
    if ranker is None:
        return {"status": "scored", **_rule_scores(evidence, "UNAVAILABLE")}
    try:
        result = ranker.rank(
            owner_id=runtime.context["actor_id"],
            authorized=True,
            query=state["query"],
            candidates=evidence,
        )
    except (AdapterUnavailable, TimeoutError) as exc:
        reason = "TIMEOUT" if isinstance(exc, TimeoutError) else "UNAVAILABLE"
        return {"status": "scored", **_rule_scores(evidence, reason)}
    verified_result = _verify_ranked(result, evidence)
    if verified_result is None:
        return {"status": "scored", **_rule_scores(evidence, "INVALID_OUTPUT")}
    verified, adapter_receipt = verified_result
    ranked = sorted(verified, key=lambda row: (-row["score"], row["candidate_id"]))
    receipt = {"method": "adapter", **adapter_receipt, "fallback_reason": None}
    return {
        "status": "scored",
        "ranked_candidate_ids": [row["candidate_id"] for row in ranked],
        "scores": ranked,
        "score_receipt": receipt,
    }


def _fallback_explanation(evidence: list[EligibleCandidate], reason: str) -> dict[str, object]:
    claims = []
    for item in evidence:
        for field in ("subject", "grade", "delivery_mode"):
            claims.append({
                "candidate_id": item["candidate_id"], "field": field,
                "value": item[field], "evidence_ref": f"{item['candidate_id']}:{field}",
            })
    return {
        "schema_version": EXPLANATION_SCHEMA,
        "claims": claims,
        "fallback": {"used": True, "reason": reason, "generator": "deterministic-v1"},
    }


def _verify_explanation(result: object, evidence: list[EligibleCandidate]) -> bool:
    if not isinstance(result, dict) or set(result) != {"schema_version", "claims", "fallback"}:
        return False
    if (
        result["schema_version"] != EXPLANATION_SCHEMA
        or not isinstance(result["claims"], list)
        or len(result["claims"]) > MAX_CANDIDATES * 3
    ):
        return False
    fallback = result["fallback"]
    if fallback != {"used": False, "reason": None, "generator": None}:
        if (
            not isinstance(fallback, dict)
            or fallback.get("used") is not True
            or fallback.get("reason") not in ("UNAVAILABLE", "TIMEOUT", "INVALID_OUTPUT")
            or fallback.get("generator") != "deterministic-v1"
        ):
            return False
        return result == _fallback_explanation(evidence, fallback["reason"])
    by_id = {item["candidate_id"]: item for item in evidence}
    seen: set[tuple[str, str]] = set()
    for claim in result["claims"]:
        if not isinstance(claim, dict) or set(claim) != {"candidate_id", "field", "value", "evidence_ref"}:
            return False
        candidate_id, field = claim["candidate_id"], claim["field"]
        if (
            not isinstance(candidate_id, str)
            or candidate_id not in by_id
            or field not in ("subject", "grade", "delivery_mode")
        ):
            return False
        if claim["value"] != by_id[candidate_id][field] or claim["evidence_ref"] != f"{candidate_id}:{field}":
            return False
        key = (candidate_id, field)
        if key in seen:
            return False
        seen.add(key)
    required = {
        (item["candidate_id"], field)
        for item in evidence
        for field in ("subject", "grade", "delivery_mode")
    }
    return seen == required


def _explain(state: RecommendationState, runtime: Runtime[GraphContext]) -> dict[str, object]:
    evidence_by_id = {item["candidate_id"]: item for item in state["evidence"]}
    ranked_ids = state["ranked_candidate_ids"]
    evidence = [evidence_by_id[candidate_id] for candidate_id in ranked_ids]
    adapter = runtime.context.get("explainer")
    reason = None
    if adapter is None:
        reason = "UNAVAILABLE"
    else:
        try:
            result = adapter.explain(
                owner_id=runtime.context["actor_id"],
                authorized=True,
                evidence=evidence,
                ranked_candidate_ids=ranked_ids,
            )
        except (AdapterUnavailable, TimeoutError) as exc:
            reason = "TIMEOUT" if isinstance(exc, TimeoutError) else "UNAVAILABLE"
        except ExplanationFallback as exc:
            reason = exc.reason
        except InvalidAdapterOutput:
            reason = "INVALID_OUTPUT"
        else:
            if _verify_explanation(result, evidence):
                return {
                    "status": "awaiting_review",
                    "explanation": result,
                    "explanation_receipt": {"method": "adapter", "verified": True},
                }
            reason = "INVALID_OUTPUT"
    return {
        "status": "awaiting_review",
        "explanation": _fallback_explanation(evidence, reason),
        "explanation_receipt": {"method": "rule_fallback", "verified": True},
    }


def _review_candidates(state: RecommendationState) -> dict[str, Status]:
    decision = interrupt({
        "event": "candidate_review",
        "candidate_ids": state["ranked_candidate_ids"],
        "score_method": state["score_receipt"]["method"],
        "explanation_fallback": state["explanation"]["fallback"]["used"],
    })
    if isinstance(decision, dict) and set(decision) == {"approved"} and decision["approved"] is True:
        return {"status": "approved"}
    return {"status": "rejected"}


def build_graph(
    *, checkpointer: InMemorySaver | None = None,
    owner_registry: CheckpointOwnerRegistry | None = None,
) -> OwnedGraphRunner:
    """Build the smoke graph; injected persistence requires its matching owner index."""
    if checkpointer is None and owner_registry is None:
        checkpointer = InMemorySaver()
        owner_registry = InMemoryCheckpointOwners()
    elif checkpointer is None or owner_registry is None:
        raise ValueError("checkpointer and owner registry must be injected together")

    builder = StateGraph(RecommendationState, context_schema=GraphContext)
    builder.add_node("validate_actor", _validate_actor)
    builder.add_node("validate_source", _validate_source)
    builder.add_node("fetch_candidates", _fetch_candidates)
    builder.add_node("validate_eligibility", _validate_eligibility)
    builder.add_node("score_candidates", _score_candidates)
    builder.add_node("explain", _explain)
    builder.add_node("review_candidates", _review_candidates)
    builder.add_edge(START, "validate_actor")
    builder.add_conditional_edges("validate_actor", _route_actor, {"source": "validate_source", "stop": END})
    builder.add_conditional_edges("validate_source", _route_source, {"fetch": "fetch_candidates", "stop": END})
    builder.add_edge("fetch_candidates", "validate_eligibility")
    builder.add_conditional_edges("validate_eligibility", _route_eligibility, {"score": "score_candidates", "stop": END})
    builder.add_edge("score_candidates", "explain")
    builder.add_edge("explain", "review_candidates")
    builder.add_edge("review_candidates", END)
    return OwnedGraphRunner(builder.compile(checkpointer=checkpointer), owner_registry)
