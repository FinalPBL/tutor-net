#!/usr/bin/env python3
"""Bounded offline CPU ONNX smoke runner for pinned intfloat/multilingual-e5-small.

Offline-only utility for T13 pre-ADR verification:
- Never downloads artifacts or makes network calls.
- Verifies confined local paths (no traversal, no symlinks) and SHA-256 digests before ORT load.
- Enforces Unicode NFC, E5 query:/passage: prefixes, bounded sequences/threads/samples,
  real CPUExecutionProvider ONNX inference with attention-mask mean pooling and L2 normalization,
  and emits a strictly sanitized JSON receipt (no raw text, vectors, or host paths).
"""

from __future__ import annotations

import argparse
import dataclasses
import hashlib
import json
import math
import os
import re
import stat
import sys
import time
import unicodedata
from pathlib import Path
from typing import Any, Callable, Sequence

# Defensive offline environment flags; this script also never imports network libraries.
os.environ["HF_HUB_OFFLINE"] = "1"
os.environ["TRANSFORMERS_OFFLINE"] = "1"

EXPECTED_MODEL_ID = "intfloat/multilingual-e5-small"
EXPECTED_REVISION = "fd1525a9fd15316a2d503bf26ab031a61d056e98"
EXPECTED_DIMENSION = 384
EXPECTED_ARTIFACTS = {
    "model": ("onnx/model.onnx", 470268510),
    "tokenizer": ("onnx/tokenizer.json", 17082730),
}
EXPECTED_MODEL_SHA256 = "ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665"
EXPECTED_PREFIXES = {"QUERY": "query: ", "PASSAGE": "passage: "}
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
CONTROL_CHAR_RE = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")

MAX_CODEPOINTS = 2000
MAX_SEQ_LEN_CAP = 512
MAX_THREADS_CAP = 4
MAX_WARMUP_CAP = 10
MAX_MEASURED_RUNS_CAP = 50
MAX_SAMPLES_CAP = 32
DEFAULT_MANIFEST = Path(__file__).resolve().with_name("manifest.json")

# Authorized synthetic TutorNET Vietnamese smoke inputs (zero real user PII).
SYNTHETIC_SAMPLES: tuple[tuple[str, str, str], ...] = (
    ("query_diacritic", "QUERY", "Toán lớp 10 ôn thi đại học"),
    ("query_folded", "QUERY", "toan lop 10 on thi dai hoc"),
    ("passage_positive", "PASSAGE", "Gia sư Toán THPT chuyên luyện thi đại học và giải tích"),
    ("passage_negative", "PASSAGE", "Dạy đàn piano cơ bản cho thiếu nhi cuối tuần"),
)


class SmokeError(RuntimeError):
    """Fail-closed domain error with a stable machine-readable code."""

    def __init__(self, code: str, detail: str) -> None:
        super().__init__(f"{code}: {detail}")
        self.code = code
        self.detail = detail


@dataclasses.dataclass(frozen=True)
class SmokeBounds:
    max_seq_len: int = 256
    threads: int = 2
    warmup_runs: int = 2
    measured_runs: int = 10
    max_samples: int = len(SYNTHETIC_SAMPLES)

    def __post_init__(self) -> None:
        if not (1 <= self.max_seq_len <= MAX_SEQ_LEN_CAP):
            raise SmokeError("INVALID_BOUNDS", f"max_seq_len must be in 1..{MAX_SEQ_LEN_CAP}")
        if not (1 <= self.threads <= MAX_THREADS_CAP):
            raise SmokeError("INVALID_BOUNDS", f"threads must be in 1..{MAX_THREADS_CAP}")
        if not (0 <= self.warmup_runs <= MAX_WARMUP_CAP):
            raise SmokeError("INVALID_BOUNDS", f"warmup_runs must be in 0..{MAX_WARMUP_CAP}")
        if not (1 <= self.measured_runs <= MAX_MEASURED_RUNS_CAP):
            raise SmokeError("INVALID_BOUNDS", f"measured_runs must be in 1..{MAX_MEASURED_RUNS_CAP}")
        if not (len(SYNTHETIC_SAMPLES) <= self.max_samples <= MAX_SAMPLES_CAP):
            raise SmokeError(
                "INVALID_BOUNDS",
                f"max_samples must be in {len(SYNTHETIC_SAMPLES)}..{MAX_SAMPLES_CAP}",
            )


def load_and_validate_manifest(manifest_path: Path) -> dict[str, Any]:
    if not manifest_path.is_file() or manifest_path.is_symlink():
        raise SmokeError("MANIFEST_INVALID", "manifest must be a regular non-symlink file")
    try:
        data = json.loads(manifest_path.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, json.JSONDecodeError) as exc:
        raise SmokeError("MANIFEST_INVALID", "unable to read the UTF-8 JSON manifest") from exc

    if not isinstance(data, dict) or data.get("schema") != "tutornet.ai-model-smoke.manifest.v1":
        raise SmokeError("MANIFEST_INVALID", "expected the smoke manifest schema")
    if data.get("license") != "MIT" or data.get("officialInt8Available") is not False:
        raise SmokeError("MANIFEST_INVALID", "expected the official MIT-licensed FP32 export")
    if data.get("modelId") != EXPECTED_MODEL_ID:
        raise SmokeError("MANIFEST_MODEL_MISMATCH", f"expected {EXPECTED_MODEL_ID}")
    if data.get("revision") != EXPECTED_REVISION:
        raise SmokeError("MANIFEST_REVISION_MISMATCH", f"expected {EXPECTED_REVISION}")
    if data.get("dimension") != EXPECTED_DIMENSION:
        raise SmokeError("MANIFEST_DIMENSION_MISMATCH", f"expected {EXPECTED_DIMENSION}")
    if data.get("maxSeqLen") != MAX_SEQ_LEN_CAP:
        raise SmokeError("MANIFEST_MAX_SEQ_MISMATCH", f"expected {MAX_SEQ_LEN_CAP}")
    if data.get("prefixes") != EXPECTED_PREFIXES:
        raise SmokeError("MANIFEST_PREFIX_MISMATCH", "expected exact E5 QUERY/PASSAGE prefixes")

    artifacts = data.get("artifacts")
    if not isinstance(artifacts, dict) or artifacts.keys() != EXPECTED_ARTIFACTS.keys():
        raise SmokeError("MANIFEST_INVALID", "expected only the official model and tokenizer")
    for name, (relative_path, expected_size) in EXPECTED_ARTIFACTS.items():
        entry = artifacts[name]
        if (not isinstance(entry, dict)
                or entry.get("relativePath") != relative_path
                or type(entry.get("expectedBytes")) is not int
                or entry["expectedBytes"] != expected_size):
            raise SmokeError("MANIFEST_INVALID", f"unexpected path or size for {name}")
        digest = entry.get("sha256")
        if not isinstance(digest, str) or not SHA256_RE.fullmatch(digest):
            raise SmokeError(
                "UNPINNED_ARTIFACT_DIGEST",
                f"{name} sha256 must be a locked 64-char lowercase hex publisher digest",
            )
        if name == "model" and digest != EXPECTED_MODEL_SHA256:
            raise SmokeError("MANIFEST_INVALID", "model digest differs from the official FP32 export")
    return data


def is_link_or_reparse_point(path: Path) -> bool:
    info = path.lstat()
    return stat.S_ISLNK(info.st_mode) or bool(
        getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT
    )


def resolve_confined_artifact(artifact_dir: Path, relative_path: str) -> Path:
    if not artifact_dir.is_dir() or is_link_or_reparse_point(artifact_dir):
        raise SmokeError("ARTIFACT_DIR_INVALID", "artifact_dir must be an existing non-symlink directory")
    rel = Path(relative_path)
    if rel.is_absolute() or ".." in rel.parts or not rel.parts:
        raise SmokeError("ARTIFACT_PATH_INVALID", f"relative path rejected: {relative_path}")

    root = artifact_dir.resolve(strict=True)
    current = root
    for part in rel.parts:
        current = current / part
        if not current.exists():
            raise SmokeError("ARTIFACT_MISSING", f"missing artifact path component: {relative_path}")
        if is_link_or_reparse_point(current):
            raise SmokeError("ARTIFACT_SYMLINK_FORBIDDEN", f"symlink rejected: {relative_path}")

    resolved = current.resolve(strict=True)
    try:
        resolved.relative_to(root)
    except ValueError as exc:
        raise SmokeError("ARTIFACT_PATH_ESCAPE", f"path escapes artifact_dir: {relative_path}") from exc

    st = os.lstat(resolved)
    if not stat.S_ISREG(st.st_mode):
        raise SmokeError("ARTIFACT_NOT_REGULAR_FILE", f"not a regular file: {relative_path}")
    return resolved


def compute_sha256(file_path: Path, chunk_size: int = 1024 * 1024) -> str:
    hasher = hashlib.sha256()
    with file_path.open("rb") as handle:
        while True:
            chunk = handle.read(chunk_size)
            if not chunk:
                break
            hasher.update(chunk)
    return hasher.hexdigest()


def verify_pinned_artifacts(artifact_dir: Path, manifest: dict[str, Any]) -> dict[str, Path]:
    verified: dict[str, Path] = {}
    for name in ("model", "tokenizer"):
        entry = manifest["artifacts"][name]
        resolved = resolve_confined_artifact(artifact_dir, entry["relativePath"])
        if resolved.stat().st_size != entry["expectedBytes"]:
            raise SmokeError("ARTIFACT_SIZE_MISMATCH", f"{name} byte size differs from the manifest")
        if compute_sha256(resolved) != entry["sha256"]:
            raise SmokeError("ARTIFACT_DIGEST_MISMATCH", f"{name} digest differs from the manifest")
        verified[name] = resolved
    return verified


def read_verified_artifact(artifact_dir: Path, name: str, entry: dict[str, Any]) -> bytes:
    """Return the exact immutable bytes the runtime will consume."""
    path = resolve_confined_artifact(artifact_dir, entry["relativePath"])
    expected_size = entry["expectedBytes"]
    with path.open("rb") as handle:
        data = handle.read(expected_size + 1)
    if len(data) != expected_size:
        raise SmokeError("ARTIFACT_SIZE_MISMATCH", f"{name} byte size differs from the manifest")
    if hashlib.sha256(data).hexdigest() != entry["sha256"]:
        raise SmokeError("ARTIFACT_DIGEST_MISMATCH", f"{name} digest differs from the manifest")
    return data


def normalize_e5_text(raw_text: str) -> str:
    if not isinstance(raw_text, str):
        raise SmokeError("INVALID_INPUT_TEXT", "text must be a string")
    if CONTROL_CHAR_RE.search(raw_text):
        raise SmokeError("INVALID_INPUT_TEXT", "control characters are forbidden")
    normalized = unicodedata.normalize("NFC", raw_text).strip()
    if not normalized:
        raise SmokeError("INVALID_INPUT_TEXT", "text must be non-blank after NFC normalization")
    if len(normalized) > MAX_CODEPOINTS:
        raise SmokeError("INVALID_INPUT_TEXT", f"text exceeds {MAX_CODEPOINTS} code points")
    return normalized



def format_e5_input(role: str, raw_text: str) -> str:
    if role not in EXPECTED_PREFIXES:
        raise SmokeError("INVALID_INPUT_ROLE", f"role must be QUERY or PASSAGE, got {role}")
    return EXPECTED_PREFIXES[role] + normalize_e5_text(raw_text)

def masked_mean_pool_and_l2_normalize_lists(
    hidden_states: Sequence[Sequence[Sequence[float]]],
    attention_mask: Sequence[Sequence[int]],
    expected_dim: int = EXPECTED_DIMENSION,
) -> list[list[float]]:
    """Pure-Python reference attention-mask mean pooling + L2 normalization for offline unit tests."""
    if len(hidden_states) != len(attention_mask) or not hidden_states:
        raise SmokeError("INVALID_TENSOR_SHAPE", "batch size mismatch or empty batch")
    output: list[list[float]] = []
    for batch_idx, (seq_vecs, mask) in enumerate(zip(hidden_states, attention_mask)):
        if len(seq_vecs) != len(mask) or not seq_vecs:
            raise SmokeError("INVALID_TENSOR_SHAPE", f"sequence length mismatch at row {batch_idx}")
        active_tokens = sum(1 for m in mask if m > 0)
        if active_tokens <= 0:
            raise SmokeError("EMPTY_ATTENTION_MASK", f"row {batch_idx} has zero active tokens")
        acc = [0.0] * expected_dim
        for vec, m in zip(seq_vecs, mask):
            if len(vec) != expected_dim:
                raise SmokeError("DIMENSION_MISMATCH", f"expected {expected_dim}, got {len(vec)}")
            if m <= 0:
                continue
            for dim_idx, val in enumerate(vec):
                if not math.isfinite(val):
                    raise SmokeError("NON_FINITE_OUTPUT", f"non-finite hidden state at row {batch_idx}")
                acc[dim_idx] += float(val)
        mean_vec = [v / active_tokens for v in acc]
        norm = math.sqrt(sum(v * v for v in mean_vec))
        if not math.isfinite(norm) or norm <= 1e-12:
            raise SmokeError("ZERO_NORM_VECTOR", f"zero or non-finite vector norm at row {batch_idx}")
        unit = [v / norm for v in mean_vec]
        if any(not math.isfinite(v) for v in unit):
            raise SmokeError("NON_FINITE_OUTPUT", f"non-finite normalized output at row {batch_idx}")
        output.append(unit)
    return output


def cosine_similarity(a: Sequence[float], b: Sequence[float]) -> float:
    if len(a) != len(b) or not a:
        raise SmokeError("DIMENSION_MISMATCH", "vectors must share non-empty dimension")
    score = sum(float(x) * float(y) for x, y in zip(a, b))
    if not math.isfinite(score):
        raise SmokeError("NON_FINITE_OUTPUT", "non-finite cosine similarity")
    return score


def percentile(values: Sequence[float], pct: float) -> float:
    if not values:
        raise SmokeError("EMPTY_METRICS", "no latency samples recorded")
    ordered = sorted(values)
    rank = max(0, min(len(ordered) - 1, math.ceil((pct / 100.0) * len(ordered)) - 1))
    return ordered[rank]


def _read_rss_mb() -> float | None:
    try:
        import resource

        usage = resource.getrusage(resource.RUSAGE_SELF).ru_maxrss
        # Linux reports KiB; macOS reports bytes.
        divisor = 1024.0 * 1024.0 if sys.platform == "darwin" else 1024.0
        return round(usage / divisor, 2)
    except Exception:
        return None


def build_sanitized_receipt(
    *,
    manifest: dict[str, Any],
    bounds: SmokeBounds,
    latencies_ms: Sequence[float],
    determinism_max_abs_diff: float,
    determinism_min_cosine: float,
    similarity_checks: dict[str, float],
    rss_mb: float | None,
) -> dict[str, Any]:
    return {
        "schema": "tutornet.ai-model-smoke.receipt.v1",
        "status": "PASS",
        "modelId": manifest["modelId"],
        "revision": manifest["revision"],
        "license": manifest["license"],
        "executionProvider": "CPUExecutionProvider",
        "dimension": manifest["dimension"],
        "artifactDigests": {
            "model": {
                "relativePath": manifest["artifacts"]["model"]["relativePath"],
                "sha256": manifest["artifacts"]["model"]["sha256"],
            },
            "tokenizer": {
                "relativePath": manifest["artifacts"]["tokenizer"]["relativePath"],
                "sha256": manifest["artifacts"]["tokenizer"]["sha256"],
            },
        },
        "bounds": {
            "maxSeqLen": bounds.max_seq_len,
            "threads": bounds.threads,
            "warmupRuns": bounds.warmup_runs,
            "measuredRuns": bounds.measured_runs,
            "sampleCount": len(SYNTHETIC_SAMPLES),
        },
        "latencyMs": {
            "p50": round(percentile(latencies_ms, 50.0), 3),
            "p95": round(percentile(latencies_ms, 95.0), 3),
            "max": round(max(latencies_ms), 3),
        },
        "peakRssMb": rss_mb,
        "determinism": {
            "maxAbsDiff": round(determinism_max_abs_diff, 8),
            "minCosine": round(determinism_min_cosine, 8),
        },
        "similarityChecks": {k: round(v, 6) for k, v in similarity_checks.items()},
    }


def _pool_and_normalize_numpy(last_hidden_state: Any, attention_mask: Any, np: Any) -> Any:
    if last_hidden_state.ndim != 3 or last_hidden_state.shape[2] != EXPECTED_DIMENSION:
        raise SmokeError("DIMENSION_MISMATCH", f"unexpected output shape {tuple(last_hidden_state.shape)}")
    if not bool(np.all(np.isfinite(last_hidden_state))):
        raise SmokeError("NON_FINITE_OUTPUT", "ONNX last_hidden_state contains NaN/Inf")
    mask = attention_mask.astype(np.float32)[:, :, None]
    counts = mask.sum(axis=1)
    if bool(np.any(counts <= 0)):
        raise SmokeError("EMPTY_ATTENTION_MASK", "tokenized input produced zero active tokens")
    pooled = (last_hidden_state.astype(np.float32) * mask).sum(axis=1) / counts
    norms = np.linalg.norm(pooled, axis=1, keepdims=True)
    if not bool(np.all(np.isfinite(norms))) or bool(np.any(norms <= 1e-12)):
        raise SmokeError("ZERO_NORM_VECTOR", "zero or non-finite pooled vector norm")
    vectors = pooled / norms
    if not bool(np.all(np.isfinite(vectors))):
        raise SmokeError("NON_FINITE_OUTPUT", "normalized vectors contain NaN/Inf")
    unit_norms = np.linalg.norm(vectors, axis=1)
    if bool(np.any(np.abs(unit_norms - 1.0) > 1e-4)):
        raise SmokeError("NORM_CHECK_FAILED", "L2 normalized vectors deviated from unit norm")
    return vectors


class E5Encoder:
    def __init__(self, tokenizer: Any, session: Any, np: Any, manifest: dict[str, Any]) -> None:
        self.tokenizer = tokenizer
        self.session = session
        self.np = np
        self.input_names = {item.name for item in session.get_inputs()}
        self.manifest = manifest

    def prepare_batch(self, batch: Sequence[tuple[str, str]]) -> Callable[[], Any]:
        if not 1 <= len(batch) <= MAX_SAMPLES_CAP:
            raise SmokeError("INVALID_BOUNDS", "embedding batch size is outside the supported bounds")
        formatted = [format_e5_input(role, text) for role, text in batch]
        encodings = self.tokenizer.encode_batch(formatted)
        np = self.np
        input_ids = np.array([enc.ids for enc in encodings], dtype=np.int64)
        attention_mask = np.array([enc.attention_mask for enc in encodings], dtype=np.int64)
        feeds = {"input_ids": input_ids, "attention_mask": attention_mask}
        if "token_type_ids" in self.input_names:
            feeds["token_type_ids"] = np.zeros_like(input_ids, dtype=np.int64)

        def encode_once() -> Any:
            outputs = self.session.run(None, feeds)
            return _pool_and_normalize_numpy(outputs[0], attention_mask, np)

        return encode_once

    def embed(self, batch: Sequence[tuple[str, str]]) -> list[list[float]]:
        return self.prepare_batch(batch)().tolist()


def load_e5_encoder(artifact_dir: Path, bounds: SmokeBounds = SmokeBounds()) -> E5Encoder:
    manifest = load_and_validate_manifest(DEFAULT_MANIFEST)
    artifacts = manifest["artifacts"]
    tokenizer_bytes = read_verified_artifact(artifact_dir, "tokenizer", artifacts["tokenizer"])
    model_bytes = read_verified_artifact(artifact_dir, "model", artifacts["model"])

    try:
        import numpy as np
        import onnxruntime as ort
        from tokenizers import Tokenizer
    except ImportError as exc:
        raise SmokeError(
            "MISSING_RUNTIME_DEPENDENCY",
            f"real ONNX CPU inference requires onnxruntime, tokenizers, and numpy: {exc.name}",
        ) from exc

    if "CPUExecutionProvider" not in ort.get_available_providers():
        raise SmokeError("CPU_PROVIDER_UNAVAILABLE", "CPUExecutionProvider is required")

    tokenizer = Tokenizer.from_str(tokenizer_bytes.decode("utf-8"))
    del tokenizer_bytes
    tokenizer.enable_truncation(max_length=bounds.max_seq_len)
    tokenizer.enable_padding(length=None, pad_id=1, pad_token="<pad>")

    options = ort.SessionOptions()
    options.intra_op_num_threads = bounds.threads
    options.inter_op_num_threads = 1
    options.execution_mode = ort.ExecutionMode.ORT_SEQUENTIAL
    options.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL

    session = ort.InferenceSession(
        model_bytes,
        sess_options=options,
        providers=["CPUExecutionProvider"],
    )
    del model_bytes
    if session.get_providers() != ["CPUExecutionProvider"]:
        raise SmokeError("CPU_PROVIDER_UNAVAILABLE", "the session must use only CPUExecutionProvider")
    return E5Encoder(tokenizer, session, np, manifest)


def run_real_onnx_smoke(
    *,
    artifact_dir: Path,
    bounds: SmokeBounds = SmokeBounds(),
) -> dict[str, Any]:
    """Execute real offline CPU ONNX inference; never fabricate or mock inference."""
    encoder = load_e5_encoder(artifact_dir, bounds)
    np = encoder.np
    encode_once = encoder.prepare_batch([(role, text) for _, role, text in SYNTHETIC_SAMPLES])

    for _ in range(bounds.warmup_runs):
        encode_once()

    latencies_ms: list[float] = []
    first_vectors = None
    last_vectors = None
    for _ in range(bounds.measured_runs):
        started = time.perf_counter()
        vectors = encode_once()
        latencies_ms.append((time.perf_counter() - started) * 1000.0)
        if first_vectors is None:
            first_vectors = vectors
        last_vectors = vectors

    assert first_vectors is not None and last_vectors is not None
    max_abs_diff = float(np.max(np.abs(first_vectors - last_vectors)))
    min_cosine = min(
        cosine_similarity(first_vectors[i].tolist(), last_vectors[i].tolist())
        for i in range(len(SYNTHETIC_SAMPLES))
    )
    if max_abs_diff > 1e-5 or min_cosine < 0.99999:
        raise SmokeError(
            "DETERMINISM_FAILED",
            f"repeatability drifted (max_abs_diff={max_abs_diff}, min_cosine={min_cosine})",
        )

    q_diacritic, q_folded, p_pos, p_neg = (first_vectors[i].tolist() for i in range(4))
    checks = {
        "diacriticQueryToPositive": cosine_similarity(q_diacritic, p_pos),
        "diacriticQueryToNegative": cosine_similarity(q_diacritic, p_neg),
        "foldedQueryToPositive": cosine_similarity(q_folded, p_pos),
        "foldedQueryToNegative": cosine_similarity(q_folded, p_neg),
    }
    if checks["diacriticQueryToPositive"] <= checks["diacriticQueryToNegative"]:
        raise SmokeError("SIMILARITY_REGRESSION", "diacritic query did not rank positive above negative")
    if checks["foldedQueryToPositive"] <= checks["foldedQueryToNegative"]:
        raise SmokeError("SIMILARITY_REGRESSION", "folded query did not rank positive above negative")

    return build_sanitized_receipt(
        manifest=encoder.manifest,
        bounds=bounds,
        latencies_ms=latencies_ms,
        determinism_max_abs_diff=max_abs_diff,
        determinism_min_cosine=min_cosine,
        similarity_checks=checks,
        rss_mb=_read_rss_mb(),
    )


def parse_args(argv: Sequence[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Bounded offline CPU ONNX smoke for multilingual-e5-small")
    parser.add_argument("--artifact-dir", type=Path, required=True, help="Confined local directory containing onnx/ artifacts")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--admit-only", action="store_true", help="Verify local artifacts without loading them (default)")
    mode.add_argument("--run-cpu", action="store_true", help="Run CPU inference after reviewed artifact admission")
    parser.add_argument("--max-seq-len", type=int, default=256)
    parser.add_argument("--threads", type=int, default=2)
    parser.add_argument("--warmup-runs", type=int, default=2)
    parser.add_argument("--measured-runs", type=int, default=10)
    parser.add_argument("--receipt-out", type=Path, default=None, help="Optional path to write sanitized JSON receipt")
    return parser.parse_args(argv)


def main(argv: Sequence[str] | None = None) -> int:
    args = parse_args(argv)
    bounds = SmokeBounds(
        max_seq_len=args.max_seq_len,
        threads=args.threads,
        warmup_runs=args.warmup_runs,
        measured_runs=args.measured_runs,
    )
    if args.run_cpu:
        receipt = run_real_onnx_smoke(artifact_dir=args.artifact_dir, bounds=bounds)
    else:
        manifest = load_and_validate_manifest(DEFAULT_MANIFEST)
        verify_pinned_artifacts(args.artifact_dir, manifest)
        receipt = {
            "schema": "tutornet.ai-model-smoke.admission.v1",
            "status": "ADMITTED",
            "modelId": manifest["modelId"],
            "revision": manifest["revision"],
            "artifactDigests": {
                name: entry["sha256"] for name, entry in manifest["artifacts"].items()
            },
        }
    rendered = json.dumps(receipt, indent=2, sort_keys=True)
    if args.receipt_out is not None:
        args.receipt_out.parent.mkdir(parents=True, exist_ok=True)
        args.receipt_out.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except SmokeError as err:
        print(json.dumps({"status": "ERROR", "code": err.code, "detail": err.detail}), file=sys.stderr)
        raise SystemExit(2)
