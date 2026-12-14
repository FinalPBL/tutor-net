import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "ai-model-smoke"))
from local_ranker import parse_request


REQUEST = {"query": "Đại số", "passages": ["Piano", "Toán lớp 10"],
           "subject": "math", "grade": "10", "deliveryMode": "ONLINE"}


class LocalRankerProtocolTest(unittest.TestCase):
    def test_accepts_only_matching_projection(self):
        self.assertEqual(parse_request(json.dumps(REQUEST).encode()), REQUEST)

    def test_rejects_private_extra_fields_and_invalid_batches(self):
        for invalid in (
            {**REQUEST, "ownerId": "unneeded"},
            {**REQUEST, "passages": ["only one"]},
            {**REQUEST, "passages": ["x"] * 17},
            {**REQUEST, "passages": ["x", "a" * 2001]},
            {**REQUEST, "deliveryMode": "REMOTE"},
        ):
            with self.subTest(invalid=invalid.keys()):
                with self.assertRaises(ValueError):
                    parse_request(json.dumps(invalid).encode())

    def test_rejects_duplicate_keys(self):
        with self.assertRaises(ValueError):
            parse_request(json.dumps(REQUEST).encode()[:-1] + b', "query": "second"}')
