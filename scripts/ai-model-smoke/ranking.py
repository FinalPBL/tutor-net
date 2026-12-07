"""Offline owner-scoped ranking for the synthetic T13 pilot."""
from __future__ import annotations

import math
from collections.abc import Callable, Sequence
from dataclasses import dataclass

from smoke import (
    EXPECTED_DIMENSION,
    EXPECTED_MODEL_ID,
    EXPECTED_REVISION,
    MAX_CODEPOINTS,
    SmokeError,
    cosine_similarity,
    normalize_e5_text,
)

MAX_RANK_CANDIDATES = 16


@dataclass(frozen=True)
class OwnerCandidate:
    candidate_id: str
    owner_id: str
    passage: str
    eligible: bool


def _valid_id(value: str) -> bool:
    return isinstance(value, str) and 0 < len(value) <= 128 and value.isprintable() and value == value.strip()


def _normalize(text: str) -> str:
    if not isinstance(text, str) or len(text) > MAX_CODEPOINTS:
        raise SmokeError("INVALID_INPUT_TEXT", "ranking text must be a bounded string")
    return normalize_e5_text(text)


def rank_owner_candidates(
    *,
    owner_id: str,
    authorized: bool,
    query: str,
    candidates: Sequence[OwnerCandidate],
    embed: Callable[[Sequence[tuple[str, str]]], Sequence[Sequence[float]]] | None,
) -> dict[str, object]:
    """Rank trusted owner facts. The caller must establish authorization before calling."""
    if authorized is not True or not _valid_id(owner_id):
        raise SmokeError("OWNER_AUTHORIZATION_REQUIRED", "verified owner authorization is required")
    if not isinstance(candidates, Sequence) or not 1 <= len(candidates) <= MAX_RANK_CANDIDATES:
        raise SmokeError("INVALID_CANDIDATE_COUNT", "expected 1 to 16 eligible candidates")

    batch = [("QUERY", _normalize(query))]
    ids: list[str] = []
    seen: set[str] = set()
    for candidate in candidates:
        if (
            not isinstance(candidate, OwnerCandidate)
            or candidate.owner_id != owner_id
            or candidate.eligible is not True
            or not _valid_id(candidate.candidate_id)
            or candidate.candidate_id in seen
        ):
            raise SmokeError("INVALID_OWNER_CANDIDATE", "candidate facts are missing, ineligible or out of scope")
        ids.append(candidate.candidate_id)
        seen.add(candidate.candidate_id)
        batch.append(("PASSAGE", _normalize(candidate.passage)))

    if embed is None:
        raise SmokeError("RANK_EMBEDDER_UNAVAILABLE", "the admitted E5 encoder is required")
    vectors = embed(tuple(batch))
    if not isinstance(vectors, Sequence) or len(vectors) != len(batch):
        raise SmokeError("INVALID_RANK_EMBEDDINGS", "encoder must return one vector per input")
    for vector in vectors:
        if (
            not isinstance(vector, Sequence)
            or len(vector) != EXPECTED_DIMENSION
            or any(type(x) not in (int, float) or not -1.0001 <= x <= 1.0001 for x in vector)
            or not math.isclose(math.hypot(*vector), 1.0, abs_tol=1e-4)
        ):
            raise SmokeError("INVALID_RANK_EMBEDDINGS", "encoder must return finite normalized 384-dimensional vectors")

    scores = [(candidate_id, cosine_similarity(vectors[0], vector)) for candidate_id, vector in zip(ids, vectors[1:])]
    scores.sort(key=lambda pair: (-pair[1], pair[0]))
    return {
        "modelId": EXPECTED_MODEL_ID,
        "revision": EXPECTED_REVISION,
        "availability": "AVAILABLE",
        "baselineCandidateIds": ids,
        "ranked": [{"candidateId": candidate_id, "cosine": score} for candidate_id, score in scores],
    }
