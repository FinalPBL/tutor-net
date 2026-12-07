import math
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ranking import OwnerCandidate, rank_owner_candidates
from smoke import EXPECTED_REVISION, SmokeError


def vector(first, second):
    return [first, second] + [0.0] * 382


class OwnerRankingTest(unittest.TestCase):
    def rank(self, candidates, embed, *, authorized=True, query="  Toa\u0301n  "):
        return rank_owner_candidates(
            owner_id="owner-1", authorized=authorized, query=query,
            candidates=candidates, embed=embed,
        )

    def test_real_cosine_sort_keeps_baseline_and_exact_ids(self):
        candidates = [
            OwnerCandidate("item-Z", "owner-1", "  Gia su\u031b  ", True),
            OwnerCandidate("item-low", "owner-1", "Piano", True),
            OwnerCandidate("item-A", "owner-1", "Math", True),
        ]

        def embed(batch):
            self.assertEqual(batch, (
                ("QUERY", "Toán"), ("PASSAGE", "Gia sư"),
                ("PASSAGE", "Piano"), ("PASSAGE", "Math"),
            ))
            return [vector(1.0, 0.0), vector(0.8, 0.6), vector(0.0, 1.0), vector(0.8, 0.6)]

        result = self.rank(candidates, embed)
        self.assertEqual(result["revision"], EXPECTED_REVISION)
        self.assertEqual(result["availability"], "AVAILABLE")
        self.assertEqual(result["baselineCandidateIds"], ["item-Z", "item-low", "item-A"])
        self.assertEqual(result["ranked"], [
            {"candidateId": "item-A", "cosine": 0.8},
            {"candidateId": "item-Z", "cosine": 0.8},
            {"candidateId": "item-low", "cosine": 0.0},
        ])

    def test_rejects_ineligible_cross_owner_missing_and_duplicate_facts_before_embedding(self):
        good = OwnerCandidate("item-A", "owner-1", "Math", True)
        cases = [
            ([good], False, "Math", "OWNER_AUTHORIZATION_REQUIRED"),
            ([OwnerCandidate("item-B", "owner-2", "Math", True)], True, "Math", "INVALID_OWNER_CANDIDATE"),
            ([OwnerCandidate("item-B", "owner-1", "Math", False)], True, "Math", "INVALID_OWNER_CANDIDATE"),
            ([OwnerCandidate("item-B", "owner-1", None, True)], True, "Math", "INVALID_INPUT_TEXT"),
            ([good, good], True, "Math", "INVALID_OWNER_CANDIDATE"),
            ([good], True, "", "INVALID_INPUT_TEXT"),
            ([good] * 17, True, "Math", "INVALID_CANDIDATE_COUNT"),
        ]
        for candidates, authorized, query, code in cases:
            with self.subTest(code=code), self.assertRaises(SmokeError) as error:
                self.rank(candidates, lambda _: self.fail("embedded invalid facts"),
                          authorized=authorized, query=query)
            self.assertEqual(error.exception.code, code)

    def test_invalid_embeddings_cannot_produce_scores_or_fallback(self):
        candidate = OwnerCandidate("item-A", "owner-1", "Math", True)
        for rows in (
            [vector(1.0, 0.0)],
            [vector(1.0, 0.0), [1.0]],
            [vector(1.0, 0.0), vector(math.nan, 0.0)],
            [vector(1.0, 0.0), vector(2.0, 0.0)],
        ):
            with self.subTest(rows=len(rows)), self.assertRaises(SmokeError) as error:
                self.rank([candidate], lambda _: rows)
            self.assertEqual(error.exception.code, "INVALID_RANK_EMBEDDINGS")

    def test_unavailable_encoder_has_no_ranked_output(self):
        candidate = OwnerCandidate("item-A", "owner-1", "Math", True)
        with self.assertRaises(SmokeError) as error:
            self.rank([candidate], None)
        self.assertEqual(error.exception.code, "RANK_EMBEDDER_UNAVAILABLE")
