"""Explicit, separately admitted E-AI-02 local runtime check."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ranking import OwnerCandidate, rank_owner_candidates
from smoke import SYNTHETIC_SAMPLES, load_e5_encoder


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifact-dir", required=True, type=Path)
    args = parser.parse_args()

    encoder = load_e5_encoder(args.artifact_dir)
    texts = {name: text for name, _, text in SYNTHETIC_SAMPLES}
    owner = "fixture-owner"
    candidates = [
        OwnerCandidate("fixture-negative", owner, texts["passage_negative"], True),
        OwnerCandidate("fixture-positive", owner, texts["passage_positive"], True),
    ]
    cases = {}
    for query_id in ("query_diacritic", "query_folded"):
        result = rank_owner_candidates(
            owner_id=owner,
            authorized=True,
            query=texts[query_id],
            candidates=candidates,
            embed=encoder.embed,
        )
        if result["baselineCandidateIds"] != ["fixture-negative", "fixture-positive"]:
            raise RuntimeError("synthetic baseline differs")
        if [row["candidateId"] for row in result["ranked"]] != ["fixture-positive", "fixture-negative"]:
            raise RuntimeError("positive passage was not ranked above the negative baseline")
        cases[query_id] = result
    print(json.dumps({"status": "PASS", "scope": "synthetic-only-local-cpu", "cases": cases}, indent=2))


if __name__ == "__main__":
    main()
