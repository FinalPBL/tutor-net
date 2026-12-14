"""Loopback-only E5 ranker for the authenticated AI Matching service."""

from __future__ import annotations

import argparse
import json
import os
from http.server import BaseHTTPRequestHandler, HTTPServer
from itertools import groupby
from pathlib import Path

from graph_ranking import build_graph, OwnerCandidate, T13RankingAdapter, load_e5_encoder, rank_owner_candidates
from ranking import MAX_RANK_CANDIDATES
from smoke import EXPECTED_REVISION, SmokeError, normalize_e5_text

MAX_CANDIDATES = 100
MAX_REQUEST_BYTES = 805_000


def _unique_fields(pairs):
    fields = dict(pairs)
    if len(fields) != len(pairs):
        raise ValueError("duplicate field")
    return fields


def parse_request(body: bytes) -> dict:
    if len(body) > MAX_REQUEST_BYTES:
        raise ValueError("oversized request")
    try:
        request = json.loads(body.decode("utf-8"), object_pairs_hook=_unique_fields)
        if not isinstance(request, dict) or request.keys() != {
            "query", "passages", "subject", "grade", "deliveryMode"
        }:
            raise ValueError("invalid fields")
        passages = request["passages"]
        if not isinstance(passages, list) or not 2 <= len(passages) <= MAX_CANDIDATES:
            raise ValueError("invalid candidate count")
        for key, limit in (("query", 255), ("subject", 120), ("grade", 120)):
            if len(request[key]) > limit:
                raise ValueError("invalid field length")
            request[key] = normalize_e5_text(request[key])
        if request["deliveryMode"] not in ("ONLINE", "OFFLINE", "BOTH"):
            raise ValueError("invalid delivery mode")
        request["passages"] = [normalize_e5_text(passage) for passage in passages]
        return request
    except (TypeError, SmokeError, RecursionError) as exc:
        raise ValueError("invalid matching request") from exc


class _EligibleFacts:
    def __init__(self, data: dict, start: int) -> None:
        self.data = data
        self.start = start

    def fetch_candidates(self, tenant_id, actor_id, source_id, *, limit):
        end = self.start + min(limit, MAX_RANK_CANDIDATES)
        return [
            {"candidate_id": f"{position:02}", "owner_id": actor_id, "source_id": source_id,
             "eligible": True, "passage": passage, "subject": self.data["subject"],
             "grade": self.data["grade"], "delivery_mode": self.data["deliveryMode"]}
            for position, passage in enumerate(self.data["passages"][self.start:end], self.start)
        ]


def rank_complete_page(data: dict, ranker: T13RankingAdapter) -> dict:
    scores = []
    count = len(data["passages"])
    for start in range(0, count, MAX_RANK_CANDIDATES):
        snapshot = build_graph().start(
            {"actor_type": "learner", "source_id": "matching-request", "query": data["query"]},
            context={"tenant_id": "local", "actor_id": "verified-matching",
                     "run_id": "matching-request", "adapter": _EligibleFacts(data, start),
                     "ranker": ranker, "explainer": None},
            thread_id="matching-request",
        )
        receipt = snapshot.get("score_receipt", {})
        if receipt.get("engine") != "t13-owner-ranking" or receipt.get("revision") != EXPECTED_REVISION:
            raise ValueError("model ranking unavailable")
        scores.extend((int(row["candidate_id"]), round(row["score"], 6)) for row in snapshot["scores"])
    if len(scores) != count or {position for position, _ in scores} != set(range(count)):
        raise ValueError("incomplete model scores")
    scores.sort(key=lambda row: (-row[1], row[0]))
    groups = [[position for position, _ in group] for _, group in groupby(scores, key=lambda row: row[1])]
    return {"revision": EXPECTED_REVISION, "groups": groups}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifact-dir", required=True, type=Path)
    parser.add_argument("--port", required=True, type=int, choices=range(1, 65536), metavar="PORT")
    args = parser.parse_args()
    os.environ["LANGSMITH_TRACING"] = "false"
    os.environ["LANGCHAIN_TRACING_V2"] = "false"
    encoder = load_e5_encoder(args.artifact_dir)
    ranker = T13RankingAdapter(
        rank_owner_candidates=rank_owner_candidates, owner_candidate_type=OwnerCandidate, embed=encoder.embed
    )

    class Handler(BaseHTTPRequestHandler):
        timeout = 5

        def log_message(self, format, *args):
            pass

        def do_POST(self):
            if self.path != "/rank":
                self.send_error(404)
                return
            if (self.headers.get_all("Host") != [f"127.0.0.1:{args.port}"]
                    or self.headers.get("Origin") is not None
                    or self.headers.get("Authorization") is not None
                    or self.headers.get("Cookie") is not None
                    or self.headers.get_content_type() != "application/json"):
                self.send_error(403)
                return
            try:
                lengths = self.headers.get_all("Content-Length") or []
                if len(lengths) != 1 or self.headers.get("Transfer-Encoding") is not None:
                    raise ValueError("invalid framing")
                length = int(lengths[0])
                if not 0 < length <= MAX_REQUEST_BYTES:
                    raise ValueError("invalid length")
                body = self.rfile.read(length)
                if len(body) != length:
                    raise ValueError("incomplete request")
                data = parse_request(body)
            except (OSError, ValueError):
                self.send_error(400)
                return
            try:
                payload = json.dumps(rank_complete_page(data, ranker)).encode()
            except Exception:
                self.send_error(503)
                return
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            try:
                self.wfile.write(payload)
            except OSError:
                return

    with HTTPServer(("127.0.0.1", args.port), Handler) as server:
        server.serve_forever()


if __name__ == "__main__":
    main()
