import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ai-model-smoke"))
from local_ranker import parse_request, rank_complete_page


REQUEST = {"query": "Đại số", "passages": ["Piano", "Toán lớp 10"],
           "subject": "math", "grade": "10", "deliveryMode": "ONLINE"}


class LocalRankerProtocolTest(unittest.TestCase):
    def test_accepts_only_matching_projection(self):
        self.assertEqual(parse_request(json.dumps(REQUEST).encode()), REQUEST)

    def test_accepts_full_search_page(self):
        full_page = {**REQUEST, "passages": ["Synthetic profile"] * 100}
        self.assertEqual(parse_request(json.dumps(full_page).encode()), full_page)

    def test_rejects_private_extra_fields_and_invalid_batches(self):
        for invalid in (
            {**REQUEST, "ownerId": "unneeded"},
            {**REQUEST, "passages": ["only one"]},
            {**REQUEST, "passages": ["x"] * 101},
            {**REQUEST, "passages": ["x", "a" * 2001]},
            {**REQUEST, "deliveryMode": "REMOTE"},
        ):
            with self.subTest(invalid=invalid.keys()):
                with self.assertRaises(ValueError):
                    parse_request(json.dumps(invalid).encode())

    def test_rejects_duplicate_keys(self):
        with self.assertRaises(ValueError):
            parse_request(json.dumps(REQUEST).encode()[:-1] + b', "query": "second"}')

    def test_compares_verified_scores_across_graph_batches_and_preserves_ties(self):
        data = {**REQUEST, "passages": ["Synthetic profile"] * 18}
        result = rank_complete_page(data, _FixtureScores())
        self.assertEqual(result, {
            "revision": "fd1525a9fd15316a2d503bf26ab031a61d056e98",
            "groups": [[16], [0, 17], list(range(1, 16))],
        })

    def test_missing_scores_in_final_batch_rejects_entire_pool(self):
        data = {**REQUEST, "passages": ["Synthetic profile"] * 17}
        with self.assertRaisesRegex(ValueError, "model ranking unavailable"):
            rank_complete_page(data, _FixtureScores(drop_final=True))


class _FixtureScores:
    """Exercise graph and aggregation contracts without loading a model."""

    def __init__(self, drop_final=False):
        self.drop_final = drop_final

    def rank(self, *, owner_id, authorized, query, candidates):
        ids = [item["candidate_id"] for item in candidates]
        scores = {0: 0.4000001, 16: 0.9, 17: 0.4000002}
        return {
            "modelId": "intfloat/multilingual-e5-small",
            "revision": "fd1525a9fd15316a2d503bf26ab031a61d056e98",
            "availability": "AVAILABLE",
            "baselineCandidateIds": ids,
            "ranked": [{"candidateId": candidate, "cosine": scores.get(int(candidate), 0.1)}
                       for candidate in ids if not (self.drop_final and candidate == "16")],
        }
