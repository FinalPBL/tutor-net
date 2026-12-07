"""Offline, provider-neutral T14 contract validator. No model or network client."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path
from typing import Any


EVIDENCE_VERSION = "tutornet.ai-llm-evidence.v1"
EXTRACTION_VERSION = "tutornet.ai-llm-extraction.v1"
EXPLANATION_VERSION = "tutornet.ai-llm-explanation.v1"
TELEMETRY_VERSION = "tutornet.ai-llm-telemetry.v1"
RUNTIME_RECEIPT_VERSION = "tutornet.ai-llm-runtime-receipt.v1"
RUNTIME_VERSION = "b13040"
RUNTIME_ARTIFACT_SHA256 = "f0c2e6efc8b4c31448561d84df1c33285704720fcc26a220d8d4e02cec5a32fe"
MODEL_ARTIFACT_SHA256 = "9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031"
SYNTHETIC_PROVENANCE = "UNVERIFIED_SYNTHETIC"
ALLOWED_FIELDS = {"subject", "grade", "deliveryMode"}
ALLOWED_SOURCES = {"opportunity", "profile", "search"}
ALLOWED_VALUES = {
    "subject": {"mathematics", "english", "science", "literature"},
    "grade": {str(grade) for grade in range(1, 13)},
    "deliveryMode": {"online", "in_person", "hybrid"},
}
FIELD_FOR_CODE = {"SUBJECT": "subject", "GRADE": "grade", "DELIVERY_MODE": "deliveryMode"}
ARRAY_FOR_FIELD = {"subject": "subjects", "grade": "grades", "deliveryMode": "deliveryModes"}
FALLBACK_REASONS = {"INVALID_OUTPUT", "PROVIDER_UNAVAILABLE", "DEADLINE_EXCEEDED"}
MAX_DOCUMENT_BYTES = 64 * 1024
MAX_EVIDENCE = 40
MAX_CLAIMS = 40
MAX_TEXT = 120
_SAFE_ID = re.compile(r"^[A-Za-z0-9._:-]{1,80}$")
_OPAQUE_REVISION = re.compile(r"^(?:[a-fA-F0-9]{7,64}|synthetic-[a-fA-F0-9]{7,64})$")
MAX_JSON_DEPTH = 32


class ContractError(ValueError):
    """Raised when a document violates the versioned contract."""


class JsonInputError(ContractError):
    """Bounded JSON failure with an allowlisted diagnostic category."""

    def __init__(self, diagnostic_code: str, message: str):
        self.diagnostic_code = diagnostic_code
        super().__init__(message)


def _object(value: Any, required: set[str], where: str) -> dict[str, Any]:
    if not isinstance(value, dict):
        raise ContractError(f"{where} must be an object")
    missing = required - value.keys()
    extra = value.keys() - required
    if missing:
        raise ContractError(f"{where} missing required fields")
    if extra:
        raise ContractError(f"{where} has unexpected fields")
    return value


def _text(value: Any, where: str, limit: int = MAX_TEXT) -> str:
    if not isinstance(value, str) or not value.strip() or len(value) > limit:
        raise ContractError(f"{where} must be non-empty text within the size limit")
    return value


def _unique_text_list(value: Any, where: str, *, max_items: int = MAX_EVIDENCE) -> list[str]:
    if not isinstance(value, list) or len(value) > max_items:
        raise ContractError(f"{where} must be a bounded list")
    values = [_text(item, where) for item in value]
    if len(values) != len(set(values)):
        raise ContractError(f"{where} contains duplicate values")
    return values


def _read_json(path: Path) -> Any:
    return parse_json_bytes(path.read_bytes())


def parse_json_bytes(raw: bytes) -> Any:
    """Parse bounded UTF-8 JSON from a subprocess without writing raw output to disk."""
    if len(raw) > MAX_DOCUMENT_BYTES:
        raise JsonInputError("OUTPUT_LIMIT_EXCEEDED", "input document exceeds 64 KiB limit")
    try:
        decoded = raw.decode("utf-8")
    except UnicodeDecodeError as exc:
        raise JsonInputError("NON_JSON_OUTPUT", "input is not valid UTF-8 JSON") from exc
    depth = 0
    in_string = False
    escaped = False
    for char in decoded:
        if in_string:
            if escaped:
                escaped = False
            elif char == "\\":
                escaped = True
            elif char == '"':
                in_string = False
        elif char == '"':
            in_string = True
        elif char in "[{":
            depth += 1
            if depth > MAX_JSON_DEPTH:
                raise JsonInputError("JSON_DEPTH_LIMIT", "input exceeds maximum JSON nesting depth")
        elif char in "]}":
            depth -= 1

    def unique_object(pairs: list[tuple[str, Any]]) -> dict[str, Any]:
        result: dict[str, Any] = {}
        for key, value in pairs:
            if key in result:
                raise JsonInputError("DUPLICATE_JSON_KEYS", "input document contains duplicate object keys")
            result[key] = value
        return result

    try:
        return json.loads(decoded, object_pairs_hook=unique_object, parse_constant=lambda _: (_ for _ in ()).throw(ContractError("invalid JSON number")))
    except RecursionError as exc:
        raise JsonInputError("JSON_DEPTH_LIMIT", "input exceeds maximum JSON nesting depth") from exc
    except json.JSONDecodeError as exc:
        incomplete = exc.pos >= len(decoded.rstrip()) or "Unterminated string" in exc.msg
        code = "INCOMPLETE_JSON" if incomplete else "NON_JSON_OUTPUT"
        raise JsonInputError(code, "input is not valid UTF-8 JSON") from exc


def validate_evidence(document: Any) -> dict[str, dict[str, str]]:
    _object(document, {"schemaVersion", "dataset", "evidence"}, "evidence document")
    if document["schemaVersion"] != EVIDENCE_VERSION:
        raise ContractError("unsupported evidence schemaVersion")
    if document["dataset"] != "tutornet.synthetic.v1":
        raise ContractError("evidence dataset must be explicitly synthetic")
    items = document["evidence"]
    if not isinstance(items, list) or len(items) > MAX_EVIDENCE:
        raise ContractError("evidence must be a bounded list of at most 40 records")

    by_id: dict[str, dict[str, str]] = {}
    for item in items:
        _object(item, {"id", "field", "value", "source", "revision", "provenanceTrust"}, "evidence record")
        if item["provenanceTrust"] != SYNTHETIC_PROVENANCE:
            raise ContractError("evidence provenance must be unverified synthetic")
        evidence_id = _text(item["id"], "evidence id", 80)
        if not _SAFE_ID.fullmatch(evidence_id):
            raise ContractError("evidence id has invalid characters")
        if evidence_id in by_id:
            raise ContractError("duplicate evidence id")
        field = _text(item["field"], "evidence field", 40)
        if field not in ALLOWED_FIELDS:
            raise ContractError("evidence field is not permitted")
        source = _text(item["source"], "evidence source", 40)
        if source not in ALLOWED_SOURCES:
            raise ContractError("evidence source is not permitted")
        value = _text(item["value"], "evidence value")
        if value not in ALLOWED_VALUES[field]:
            raise ContractError("evidence value is not permitted for this synthetic field")
        revision = _text(item["revision"], "evidence revision", 80)
        if not _OPAQUE_REVISION.fullmatch(revision):
            raise ContractError("evidence revision must be an opaque revision token")
        by_id[evidence_id] = {
            "field": field,
            "value": value,
            "source": source,
            "revision": revision,
            "provenanceTrust": SYNTHETIC_PROVENANCE,
        }
    return by_id


def validate_result(result: Any, evidence_document: Any) -> dict[str, Any]:
    evidence = validate_evidence(evidence_document)
    _object(result, {"schemaVersion", "language", "extraction", "claims", "fallback"}, "explanation")
    if result["schemaVersion"] != EXPLANATION_VERSION:
        raise ContractError("unsupported explanation schemaVersion")
    if not isinstance(result["language"], str) or result["language"] not in {"vi", "en"}:
        raise ContractError("language must be vi or en")

    extraction = _object(result["extraction"], {"schemaVersion", "subjects", "grades", "deliveryModes", "evidenceRefs"}, "extraction")
    if extraction["schemaVersion"] != EXTRACTION_VERSION:
        raise ContractError("unsupported extraction schemaVersion")
    refs = _unique_text_list(extraction["evidenceRefs"], "extraction evidenceRefs")
    if any(ref not in evidence for ref in refs):
        raise ContractError("extraction references unknown evidence")
    extraction_fields = {
        "subject": _unique_text_list(extraction["subjects"], "extraction subjects"),
        "grade": _unique_text_list(extraction["grades"], "extraction grades"),
        "deliveryMode": _unique_text_list(extraction["deliveryModes"], "extraction deliveryModes"),
    }
    for field, values in extraction_fields.items():
        supported = {evidence[ref]["value"] for ref in refs if evidence[ref]["field"] == field}
        if not set(values) <= supported:
            raise ContractError("extraction value is not grounded in cited evidence")

    claims = result["claims"]
    if not isinstance(claims, list) or len(claims) > MAX_CLAIMS:
        raise ContractError("claims must be a bounded list of at most 40 records")
    seen_claims: set[tuple[str, str]] = set()
    for claim in claims:
        _object(claim, {"code", "value", "evidenceRefs"}, "claim")
        code = _text(claim["code"], "claim code", 40)
        if code not in FIELD_FOR_CODE:
            raise ContractError("claim code is not permitted")
        value = _text(claim["value"], "claim value")
        claim_refs = _unique_text_list(claim["evidenceRefs"], "claim evidenceRefs", max_items=MAX_EVIDENCE)
        if not claim_refs or any(ref not in evidence for ref in claim_refs):
            raise ContractError("claim must cite known evidence")
        field = FIELD_FOR_CODE[code]
        if not any(evidence[ref]["field"] == field and evidence[ref]["value"] == value for ref in claim_refs):
            raise ContractError("claim value is not supported by cited evidence")
        if value not in extraction_fields[field]:
            raise ContractError("claim value is absent from typed extraction")
        key = (code, value)
        if key in seen_claims:
            raise ContractError("duplicate claim")
        seen_claims.add(key)

    fallback = _object(result["fallback"], {"used", "reason", "generator"}, "fallback provenance")
    if not isinstance(fallback["used"], bool):
        raise ContractError("fallback provenance used must be boolean")
    if fallback["used"]:
        if (
            not isinstance(fallback["reason"], str)
            or fallback["reason"] not in FALLBACK_REASONS
            or fallback["generator"] != "deterministic-v1"
        ):
            raise ContractError("fallback provenance is invalid")
        expected = _fallback_from_index(evidence_document, result["language"], fallback["reason"])
        if result != expected:
            raise ContractError("fallback provenance does not match deterministic output")
    elif fallback != {"used": False, "reason": None, "generator": None}:
        raise ContractError("non-fallback result has fallback provenance")
    return result


def _fallback_from_index(document: dict[str, Any], language: str, reason: str) -> dict[str, Any]:
    # Keep one deterministic claim per field/value and cite every source record for it.
    groups: dict[tuple[str, str], list[str]] = {}
    for item in document["evidence"]:
        groups.setdefault((item["field"], item["value"]), []).append(item["id"])
    ordered = sorted(groups)
    extraction = {"schemaVersion": EXTRACTION_VERSION}
    extraction.update({name: [] for name in ("subjects", "grades", "deliveryModes")})
    for field, value in ordered:
        extraction[ARRAY_FOR_FIELD[field]].append(value)
    extraction["evidenceRefs"] = sorted(item["id"] for item in document["evidence"])
    claims = [
        {
            "code": {"subject": "SUBJECT", "grade": "GRADE", "deliveryMode": "DELIVERY_MODE"}[field],
            "value": value,
            "evidenceRefs": sorted(groups[(field, value)]),
        }
        for field, value in ordered
    ]
    return {
        "schemaVersion": EXPLANATION_VERSION,
        "language": language,
        "extraction": extraction,
        "claims": claims,
        "fallback": {"used": True, "reason": reason, "generator": "deterministic-v1"},
    }


def build_fallback(evidence_document: Any, *, language: str, reason: str) -> dict[str, Any]:
    validate_evidence(evidence_document)
    if not isinstance(language, str) or language not in {"vi", "en"}:
        raise ContractError("language must be vi or en")
    if not isinstance(reason, str) or reason not in FALLBACK_REASONS:
        raise ContractError("fallback reason is not permitted")
    result = _fallback_from_index(evidence_document, language, reason)
    return validate_result(result, evidence_document)


def safe_telemetry_summary(input_bytes: int, output_bytes: int, result: dict[str, Any], evidence_document: Any) -> dict[str, Any]:
    """Return counts only; cost and tokens stay unknown until an approved adapter reports them."""
    for size in (input_bytes, output_bytes):
        if not isinstance(size, int) or isinstance(size, bool) or size < 0 or size > MAX_DOCUMENT_BYTES:
            raise ContractError("telemetry byte counts must be bounded non-negative integers")
    fallback = result.get("fallback") if isinstance(result, dict) else None
    if not isinstance(fallback, dict) or not isinstance(fallback.get("used"), bool):
        raise ContractError("telemetry requires a validated result")
    validate_result(result, evidence_document)
    return validate_telemetry({
        "schemaVersion": TELEMETRY_VERSION,
        "outcome": "FALLBACK" if fallback["used"] else "VALIDATED",
        "fallbackUsed": fallback["used"],
        "inputBytes": input_bytes,
        "outputBytes": output_bytes,
        "inputTokens": None,
        "outputTokens": None,
        "providerCostMicros": None,
    })


def validate_telemetry(telemetry: Any) -> dict[str, Any]:
    fields = {"schemaVersion", "outcome", "fallbackUsed", "inputBytes", "outputBytes", "inputTokens", "outputTokens", "providerCostMicros"}
    _object(telemetry, fields, "telemetry")
    if telemetry["schemaVersion"] != TELEMETRY_VERSION:
        raise ContractError("unsupported telemetry schemaVersion")
    if not isinstance(telemetry["fallbackUsed"], bool):
        raise ContractError("telemetry fallbackUsed must be boolean")
    expected = "FALLBACK" if telemetry["fallbackUsed"] else "VALIDATED"
    if telemetry["outcome"] != expected:
        raise ContractError("telemetry outcome and fallbackUsed are inconsistent")
    for name in ("inputBytes", "outputBytes"):
        value = telemetry[name]
        if not isinstance(value, int) or isinstance(value, bool) or value < 0 or value > MAX_DOCUMENT_BYTES:
            raise ContractError(f"telemetry {name} is outside the permitted range")
    for name in ("inputTokens", "outputTokens", "providerCostMicros"):
        value = telemetry[name]
        if value is not None and (not isinstance(value, int) or isinstance(value, bool) or value < 0):
            raise ContractError(f"telemetry {name} must be a non-negative integer or null")
    return telemetry


def build_runtime_receipt(result: Any, evidence_document: Any, *, runtime_sha256: Any, model_sha256: Any, elapsed_ms: int, input_bytes: int, output_bytes: int, invalid_json: bool = False) -> dict[str, Any]:
    """Emit measured artifact digests and validation status without candidate content."""
    if not isinstance(elapsed_ms, int) or isinstance(elapsed_ms, bool) or not 0 <= elapsed_ms <= 600_000:
        raise ContractError("runtime receipt elapsedMs is outside the permitted range")
    for name, size in (("inputBytes", input_bytes), ("outputBytes", output_bytes)):
        if not isinstance(size, int) or isinstance(size, bool) or not 0 <= size <= MAX_DOCUMENT_BYTES:
            raise ContractError(f"runtime receipt {name} is outside the permitted range")
    if not isinstance(invalid_json, bool):
        raise ContractError("runtime receipt invalid_json must be boolean")

    runtime_hash_ok = isinstance(runtime_sha256, str) and re.fullmatch(r"[a-f0-9]{64}", runtime_sha256) and runtime_sha256 == RUNTIME_ARTIFACT_SHA256
    model_hash_ok = isinstance(model_sha256, str) and re.fullmatch(r"[a-f0-9]{64}", model_sha256) and model_sha256 == MODEL_ARTIFACT_SHA256
    artifacts_ok = bool(runtime_hash_ok and model_hash_ok)
    validated = None
    if artifacts_ok and not invalid_json:
        try:
            validated = validate_result(result, evidence_document)
        except ContractError:
            pass
    accepted = validated is not None
    fallback_used = bool(accepted and validated["fallback"]["used"])
    return {
        "schemaVersion": RUNTIME_RECEIPT_VERSION,
        "expectedRuntime": "llama.cpp",
        "expectedRuntimeVersion": RUNTIME_VERSION,
        "runtimeArtifactSha256": runtime_sha256 if isinstance(runtime_sha256, str) and re.fullmatch(r"[a-f0-9]{64}", runtime_sha256) else None,
        "modelArtifactSha256": model_sha256 if isinstance(model_sha256, str) and re.fullmatch(r"[a-f0-9]{64}", model_sha256) else None,
        "expectedFlags": {"ctxSize": 512, "maxOutputTokens": 192, "temperature": 0, "seed": 0, "network": False, "tools": False},
        "elapsedMs": elapsed_ms,
        "inputBytes": input_bytes,
        "outputBytes": output_bytes,
        "outcome": "REJECTED" if not accepted else ("FALLBACK" if fallback_used else "VALIDATED"),
        "fallbackUsed": fallback_used,
        "resultSchemaVersion": EXPLANATION_VERSION if accepted else None,
        "rejectionCode": None if accepted else ("ARTIFACT_PIN_MISMATCH" if not artifacts_ok else ("INVALID_JSON" if invalid_json else "RESULT_CONTRACT")),
    }


def _sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as artifact:
        for chunk in iter(lambda: artifact.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Offline provider-neutral T14 contract smoke; never calls an LLM.")
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--validate", action="store_true", help="validate a model-shaped JSON result")
    modes.add_argument("--fallback", action="store_true", help="emit deterministic evidence-only fallback")
    modes.add_argument("--runtime-receipt", action="store_true", help="emit sanitized receipt for a completed offline runtime candidate; never launches a runtime")
    parser.add_argument("--evidence", required=True, type=Path)
    parser.add_argument("--result", type=Path, help="result JSON file (required with --validate)")
    parser.add_argument("--elapsed-ms", type=int, help="bounded measured runtime latency (required with --runtime-receipt)")
    parser.add_argument("--runtime-artifact", type=Path, help="already-present runtime archive to hash for --runtime-receipt")
    parser.add_argument("--model-artifact", type=Path, help="already-present model file to hash for --runtime-receipt")
    parser.add_argument("--language", choices=("vi", "en"), default="vi")
    parser.add_argument("--reason", choices=sorted(FALLBACK_REASONS), default="PROVIDER_UNAVAILABLE")
    parser.add_argument("--telemetry", action="store_true", help="print privacy-minimized telemetry only")
    args = parser.parse_args(argv)
    if args.validate and args.result is None:
        parser.error("--result is required with --validate")
    if args.runtime_receipt and any(value is None for value in (args.result, args.elapsed_ms, args.runtime_artifact, args.model_artifact)):
        parser.error("--result, --elapsed-ms, --runtime-artifact, and --model-artifact are required with --runtime-receipt")
    if args.runtime_receipt and args.telemetry:
        parser.error("--telemetry cannot be combined with --runtime-receipt")
    try:
        evidence = _read_json(args.evidence)
        if args.runtime_receipt:
            try:
                runtime_sha256 = _sha256_file(args.runtime_artifact)
            except OSError:
                runtime_sha256 = None
            try:
                model_sha256 = _sha256_file(args.model_artifact)
            except OSError:
                model_sha256 = None
            try:
                result = _read_json(args.result)
                invalid_json = False
            except (OSError, ContractError):
                result = None
                invalid_json = True
            output = build_runtime_receipt(
                result,
                evidence,
                runtime_sha256=runtime_sha256,
                model_sha256=model_sha256,
                elapsed_ms=args.elapsed_ms,
                input_bytes=args.evidence.stat().st_size,
                output_bytes=args.result.stat().st_size if args.result.exists() else 0,
                invalid_json=invalid_json,
            )
        elif args.validate:
            result = validate_result(_read_json(args.result), evidence)
            output = result
        else:
            result = build_fallback(evidence, language=args.language, reason=args.reason)
            output = result
    except (OSError, ContractError) as exc:
        print(f"contract error: {exc}", file=sys.stderr)
        return 2
    if args.telemetry and not args.runtime_receipt:
        evidence_bytes = args.evidence.stat().st_size
        result_bytes = args.result.stat().st_size if args.validate else len(json.dumps(result, ensure_ascii=False).encode("utf-8"))
        output = safe_telemetry_summary(evidence_bytes, result_bytes, result, evidence)
    print(json.dumps(output, ensure_ascii=False, sort_keys=True, separators=(",", ":")))
    return 0


if __name__ == "__main__":
    raise SystemExit(_main(sys.argv[1:]))
