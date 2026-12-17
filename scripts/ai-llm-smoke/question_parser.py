"""Loopback-only Qwen delivery-mode parser for the authenticated Assistant."""

import argparse
import json
import os
import re
import tempfile
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

import local_cpu_adapter as runtime
import smoke

MAX_REQUEST_BYTES = 6_100
EVIDENCE_MODES = {"online": "ONLINE", "offline": "OFFLINE",
                  "in person": "OFFLINE", "trực tuyến": "ONLINE", "trực tiếp": "OFFLINE"}
OPPORTUNITY_MODES = ("ONLINE", "OFFLINE", "BOTH")
OPPORTUNITY_EVIDENCE = "opportunity.deliveryMode"
QUESTION = re.compile(r"(?:prefer |can we meet |học |ưu tiên )?"
                      r"(online|offline|in person|trực tuyến|trực tiếp)[?.]?")
OUTPUT_SCHEMA = json.dumps({
    "type": "object",
    "required": ["deliveryMode", "evidence", "opportunityMode", "opportunityEvidence"],
    "additionalProperties": False,
    "properties": {
        "deliveryMode": {"enum": ["ONLINE", "OFFLINE"]},
        "evidence": {"enum": list(EVIDENCE_MODES)},
        "opportunityMode": {"enum": OPPORTUNITY_MODES},
        "opportunityEvidence": {"const": OPPORTUNITY_EVIDENCE},
    },
})


def parse_request(body: bytes) -> tuple[str, str, str]:
    data = smoke.parse_json_bytes(body)
    if (not isinstance(data, dict) or set(data) != {"question", "opportunityMode"}
            or not isinstance(data["question"], str) or data["opportunityMode"] not in OPPORTUNITY_MODES):
        raise ValueError("invalid parser request")
    phrase = data["question"].strip().lower()
    match = QUESTION.fullmatch(phrase)
    opportunity_mode = data["opportunityMode"]
    if match is None or opportunity_mode not in ("BOTH", EVIDENCE_MODES[match.group(1)]):
        raise ValueError("unsupported question")
    return phrase, match.group(1), opportunity_mode


def validate_completion(stdout: bytes, evidence: str, opportunity_mode: str) -> str:
    payload, _ = runtime._split_completion_trailer(stdout)
    result = smoke.parse_json_bytes(payload)
    expected_mode = EVIDENCE_MODES[evidence]
    if result != {"deliveryMode": expected_mode, "evidence": evidence, "opportunityMode": opportunity_mode,
                  "opportunityEvidence": OPPORTUNITY_EVIDENCE}:
        raise ValueError("ungrounded delivery mode")
    return expected_mode


def ask_model(executable: Path, model: Path, phrase: str, evidence: str, opportunity_mode: str) -> str:
    prompt = ("Extract only the delivery mode from the question. Copy the exact mode phrase "
              "as evidence. Use ONLINE for online or trực tuyến, and OFFLINE for offline, "
              "in person or trực tiếp. Copy opportunityMode and the opportunityEvidence reference "
              "from the supplied opportunity fact. Return only JSON.\n"
              + json.dumps({"question": phrase, "opportunityMode": opportunity_mode,
                            "opportunityEvidence": OPPORTUNITY_EVIDENCE}, ensure_ascii=False))
    with tempfile.TemporaryDirectory(prefix="tutornet-question-") as directory:
        prompt_path = Path(directory) / "prompt.txt"
        prompt_path.write_text(prompt, encoding="utf-8")
        schema = json.loads(OUTPUT_SCHEMA)
        schema["properties"]["evidence"]["enum"] = [evidence]
        command = runtime.build_command(executable, model, prompt_path, output_schema=json.dumps(schema))
        report = runtime.run_bounded_process(command, runtime._safe_environment(executable),
                                             executable.parent, timeout_seconds=18)
        if report["failureCode"] is not None:
            raise ValueError("local inference failed")
        return validate_completion(report["stdout"], evidence, opportunity_mode)


def main() -> None:
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--runtime-archive", required=True, type=Path)
    cli.add_argument("--executable", required=True, type=Path)
    cli.add_argument("--model", required=True, type=Path)
    cli.add_argument("--port", required=True, type=int)
    args = cli.parse_args()
    if os.environ.get(runtime.SLOT_VARIABLE) != runtime.SLOT_VALUE or not 1 <= args.port <= 65535:
        cli.error("an admitted local CPU slot and valid loopback port are required")
    executable, model = args.executable.resolve(), args.model.resolve()
    runtime.verify_artifacts(args.runtime_archive, executable, model)

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format, *args):
            pass

        def setup(self):
            super().setup()
            self.connection.settimeout(3)

        def do_POST(self):
            if self.path != "/parse":
                self.send_error(404)
                return
            if (self.headers.get_all("Host") != [f"127.0.0.1:{args.port}"]
                    or any(self.headers.get(name) is not None for name in
                           ("Origin", "Authorization", "Cookie", "Transfer-Encoding"))
                    or self.headers.get_content_type() != "application/json"):
                self.send_error(403)
                return
            lengths = self.headers.get_all("Content-Length", [])
            if len(lengths) != 1 or not re.fullmatch(r"[0-9]{1,4}", lengths[0]):
                self.send_error(400)
                return
            length = int(lengths[0])
            if not 1 <= length <= MAX_REQUEST_BYTES:
                self.send_error(413)
                return
            try:
                body = self.rfile.read(length)
                if len(body) != length:
                    raise ValueError("incomplete request")
                phrase, evidence, opportunity_mode = parse_request(body)
            except (OSError, ValueError):
                self.send_error(422)
                return
            try:
                mode = ask_model(executable, model, phrase, evidence, opportunity_mode)
            except (OSError, ValueError):
                self.send_error(503)
                return
            payload = json.dumps({"deliveryMode": mode, "opportunityMode": opportunity_mode}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(payload)))
            self.end_headers()
            self.wfile.write(payload)

    with HTTPServer(("127.0.0.1", args.port), Handler) as server:
        server.serve_forever()


if __name__ == "__main__":
    main()
