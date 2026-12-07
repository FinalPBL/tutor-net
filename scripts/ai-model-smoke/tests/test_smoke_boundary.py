"""Offline stdlib-only unit and static boundary tests for scripts/ai-model-smoke."""

from __future__ import annotations

import ast
import contextlib
import io
import hashlib
import json
import math
import sys
import tempfile
import unittest
from unittest.mock import patch
from pathlib import Path

SMOKE_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SMOKE_DIR))

import smoke  # noqa: E402

FORBIDDEN_NETWORK_MODULES = {
    "urllib",
    "urllib3",
    "requests",
    "httpx",
    "aiohttp",
    "http",
    "socket",
    "ftplib",
    "huggingface_hub",
    "transformers",
    "sentence_transformers",
}


class SmokeStaticBoundaryTest(unittest.TestCase):
    def test_smoke_source_has_zero_network_or_hub_imports(self) -> None:
        tree = ast.parse((SMOKE_DIR / "smoke.py").read_text(encoding="utf-8"))
        imported: set[str] = set()
        for node in ast.walk(tree):
            if isinstance(node, ast.Import):
                for alias in node.names:
                    imported.add(alias.name.split(".")[0])
            elif isinstance(node, ast.ImportFrom) and node.module:
                imported.add(node.module.split(".")[0])
        self.assertTrue(imported.isdisjoint(FORBIDDEN_NETWORK_MODULES), f"Forbidden imports: {imported & FORBIDDEN_NETWORK_MODULES}")

    def test_checked_in_manifest_locks_publisher_model_and_tokenizer(self) -> None:
        raw = json.loads((SMOKE_DIR / "manifest.json").read_text(encoding="utf-8"))
        self.assertEqual(raw["modelId"], "intfloat/multilingual-e5-small")
        self.assertEqual(raw["revision"], "fd1525a9fd15316a2d503bf26ab031a61d056e98")
        self.assertEqual(raw["dimension"], 384)
        self.assertFalse(raw["officialInt8Available"])
        self.assertEqual(
            raw["artifacts"]["model"]["sha256"],
            "ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665",
        )
        tokenizer = smoke.load_and_validate_manifest(SMOKE_DIR / "manifest.json")["artifacts"]["tokenizer"]
        self.assertEqual(tokenizer["expectedBytes"], 17082730)
        self.assertEqual(
            tokenizer["sha256"],
            "0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39",
        )

    def test_cli_rejects_replacement_manifest(self) -> None:
        with contextlib.redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as ctx:
            smoke.parse_args(["--artifact-dir", ".", "--manifest", "replacement.json"])
        self.assertEqual(ctx.exception.code, 2)

    def test_offline_admission_stops_on_pending_lock_before_artifact_access(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            missing_artifact_dir = Path(tmp) / "missing"
            manifest = json.loads(smoke.DEFAULT_MANIFEST.read_text(encoding="utf-8"))
            manifest["artifacts"]["tokenizer"]["sha256"] = "unreviewed"
            pending = Path(tmp) / "manifest.json"
            pending.write_text(json.dumps(manifest), encoding="utf-8")
            with patch.object(smoke, "DEFAULT_MANIFEST", pending), self.assertRaises(smoke.SmokeError) as ctx:
                smoke.main(["--artifact-dir", str(missing_artifact_dir), "--admit-only"])
            self.assertEqual(ctx.exception.code, "UNPINNED_ARTIFACT_DIGEST")

    def test_manifest_and_artifact_digest_and_path_confinement(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            onnx_dir = root / "onnx"
            onnx_dir.mkdir()
            model_bytes = b"synthetic-model-bytes-only-for-digest-check"
            tok_bytes = b'{"synthetic":true}'
            (onnx_dir / "model.onnx").write_bytes(model_bytes)
            (onnx_dir / "tokenizer.json").write_bytes(tok_bytes)

            manifest = {
                "modelId": smoke.EXPECTED_MODEL_ID,
                "revision": smoke.EXPECTED_REVISION,
                "license": "MIT",
                "dimension": 384,
                "maxSeqLen": 512,
                "prefixes": {"QUERY": "query: ", "PASSAGE": "passage: "},
                "artifacts": {
                    "model": {
                        "relativePath": "onnx/model.onnx",
                        "expectedBytes": len(model_bytes),
                        "sha256": hashlib.sha256(model_bytes).hexdigest(),
                    },
                    "tokenizer": {
                        "relativePath": "onnx/tokenizer.json",
                        "expectedBytes": len(tok_bytes),
                        "sha256": hashlib.sha256(tok_bytes).hexdigest(),
                    },
                },
            }
            verified = smoke.verify_pinned_artifacts(root, manifest)
            self.assertEqual(verified["model"].name, "model.onnx")
            self.assertEqual(verified["tokenizer"].name, "tokenizer.json")

            # Tampered artifact fails closed on SHA-256 mismatch.
            (onnx_dir / "model.onnx").write_bytes(model_bytes[:-1] + b"!")
            with self.assertRaises(smoke.SmokeError) as ctx:
                smoke.verify_pinned_artifacts(root, manifest)
            self.assertEqual(ctx.exception.code, "ARTIFACT_DIGEST_MISMATCH")

            (onnx_dir / "model.onnx").write_bytes(model_bytes + b"!")
            with self.assertRaises(smoke.SmokeError) as wrong_size:
                smoke.verify_pinned_artifacts(root, manifest)
            self.assertEqual(wrong_size.exception.code, "ARTIFACT_SIZE_MISMATCH")

            # Traversal path rejected.
            with self.assertRaises(smoke.SmokeError) as ctx2:
                smoke.resolve_confined_artifact(root, "../outside.onnx")
            self.assertEqual(ctx2.exception.code, "ARTIFACT_PATH_INVALID")

    def test_verified_runtime_bytes_survive_same_size_path_replacement(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            artifact = root / "model.onnx"
            original = b"verified"
            replacement = root / "replacement"
            replacement.write_bytes(b"modified")
            artifact.write_bytes(original)
            entry = {
                "relativePath": artifact.name,
                "expectedBytes": len(original),
                "sha256": hashlib.sha256(original).hexdigest(),
            }

            snapshot = smoke.read_verified_artifact(root, "model", entry)
            replacement.replace(artifact)

            self.assertEqual(artifact.read_bytes(), b"modified")
            self.assertEqual(snapshot, original)
            with self.assertRaises(smoke.SmokeError) as ctx:
                smoke.read_verified_artifact(root, "model", entry)
            self.assertEqual(ctx.exception.code, "ARTIFACT_DIGEST_MISMATCH")

    def test_nfc_normalization_and_e5_prefixes_and_bounds(self) -> None:
        # Decomposed NFD Vietnamese "Toa\u0301n" normalizes to NFC "Toán".
        self.assertEqual(smoke.format_e5_input("QUERY", "  Toa\u0301n lớp 10  "), "query: Toán lớp 10")
        self.assertEqual(smoke.format_e5_input("PASSAGE", "Gia sư Toán"), "passage: Gia sư Toán")

        with self.assertRaises(smoke.SmokeError) as bad_role:
            smoke.format_e5_input("OTHER", "Toán")
        self.assertEqual(bad_role.exception.code, "INVALID_INPUT_ROLE")

        with self.assertRaises(smoke.SmokeError) as blank:
            smoke.format_e5_input("QUERY", "   ")
        self.assertEqual(blank.exception.code, "INVALID_INPUT_TEXT")

        with self.assertRaises(smoke.SmokeError) as ctrl:
            smoke.format_e5_input("QUERY", "Toán\x0010")
        self.assertEqual(ctrl.exception.code, "INVALID_INPUT_TEXT")

        with self.assertRaises(smoke.SmokeError) as too_long:
            smoke.format_e5_input("PASSAGE", "a" * (smoke.MAX_CODEPOINTS + 1))
        self.assertEqual(too_long.exception.code, "INVALID_INPUT_TEXT")

        with self.assertRaises(smoke.SmokeError):
            smoke.SmokeBounds(max_seq_len=513)
        with self.assertRaises(smoke.SmokeError):
            smoke.SmokeBounds(threads=5)
        with self.assertRaises(smoke.SmokeError):
            smoke.SmokeBounds(measured_runs=51)

    def test_masked_mean_pooling_l2_normalization_and_finite_guards(self) -> None:
        # 2 tokens: token 0 active [3, 4, 0, ...], token 1 padded [999, 999, ...] must be ignored.
        dim = 384
        active_tok = [3.0, 4.0] + [0.0] * (dim - 2)
        padded_tok = [999.0, 999.0] + [999.0] * (dim - 2)
        vectors = smoke.masked_mean_pool_and_l2_normalize_lists([[active_tok, padded_tok]], [[1, 0]], expected_dim=dim)
        self.assertEqual(len(vectors), 1)
        self.assertEqual(len(vectors[0]), 384)
        self.assertAlmostEqual(vectors[0][0], 0.6, places=6)
        self.assertAlmostEqual(vectors[0][1], 0.8, places=6)
        self.assertAlmostEqual(math.sqrt(sum(v * v for v in vectors[0])), 1.0, places=6)

        # Reject NaN, wrong dimension, and zero-norm vectors.
        nan_tok = [float("nan")] + [0.0] * (dim - 1)
        with self.assertRaises(smoke.SmokeError) as nan_err:
            smoke.masked_mean_pool_and_l2_normalize_lists([[nan_tok]], [[1]], expected_dim=dim)
        self.assertEqual(nan_err.exception.code, "NON_FINITE_OUTPUT")

        with self.assertRaises(smoke.SmokeError) as dim_err:
            smoke.masked_mean_pool_and_l2_normalize_lists([[[1.0, 2.0]]], [[1]], expected_dim=dim)
        self.assertEqual(dim_err.exception.code, "DIMENSION_MISMATCH")

        zero_tok = [0.0] * dim
        with self.assertRaises(smoke.SmokeError) as zero_err:
            smoke.masked_mean_pool_and_l2_normalize_lists([[zero_tok]], [[1]], expected_dim=dim)
        self.assertEqual(zero_err.exception.code, "ZERO_NORM_VECTOR")

    def test_sanitized_receipt_omits_raw_texts_vectors_and_host_paths(self) -> None:
        raw_manifest = json.loads((SMOKE_DIR / "manifest.json").read_text(encoding="utf-8"))
        raw_manifest["artifacts"]["tokenizer"]["sha256"] = "a" * 64
        receipt = smoke.build_sanitized_receipt(
            manifest=raw_manifest,
            bounds=smoke.SmokeBounds(),
            latencies_ms=[20.0, 25.0, 40.0],
            determinism_max_abs_diff=0.0,
            determinism_min_cosine=1.0,
            similarity_checks={
                "diacriticQueryToPositive": 0.88,
                "diacriticQueryToNegative": 0.21,
                "foldedQueryToPositive": 0.84,
                "foldedQueryToNegative": 0.20,
            },
            rss_mb=512.5,
        )
        serialized = json.dumps(receipt)
        for _, _, sample_text in smoke.SYNTHETIC_SAMPLES:
            self.assertNotIn(sample_text, serialized)
        self.assertNotIn("vectors", receipt)
        self.assertNotIn("C:\\", serialized)
        self.assertNotIn("/Users/", serialized)
        self.assertEqual(receipt["dimension"], 384)
        self.assertEqual(receipt["executionProvider"], "CPUExecutionProvider")


if __name__ == "__main__":
    unittest.main()
