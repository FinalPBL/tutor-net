# T13 Offline CPU Model Smoke (`intfloat/multilingual-e5-small`)

This directory provides the **E-AI-01 synthetic CPU smoke** for the pinned local E5 model.
The smoke uses four synthetic inputs. Deployment and production integration require the separate
AI Matching architecture decision and review. E-AI-02 owner-scoped ranking has its own evidence gate.

## Pinned Publisher Provenance

| Field | Value |
|---|---|
| Model ID | `intfloat/multilingual-e5-small` |
| Immutable HF Revision | `fd1525a9fd15316a2d503bf26ab031a61d056e98` |
| License | `MIT` |
| Dimension / Max Tokens | `384` / `512` (bounded default `256`) |
| Input Prefixes | `QUERY` -> `"query: "` · `PASSAGE` -> `"passage: "` (NFC normalized) |
| Official INT8 in Pinned `onnx/` | **None** (`onnx/model.onnx` FP32 only) |
| `onnx/model.onnx` SHA-256 | `ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665` *(controller-verified, 470,268,510 bytes)* |
| `onnx/tokenizer.json` SHA-256 | `0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39` (17,082,730 bytes, [publisher LFS pointer](https://huggingface.co/intfloat/multilingual-e5-small/raw/fd1525a9fd15316a2d503bf26ab031a61d056e98/onnx/tokenizer.json)) |

## Offline boundary tests

```bash
python -I -B -m unittest discover -s scripts/ai-model-smoke/tests -p "test_*.py" -v
```

These tests use synthetic fixtures and the Python standard library.

## Artifact admission and CPU smoke

1. Obtain independent review of the exact candidate commit and approval for one isolated execution slot before provisioning artifacts, installing dependencies, or running inference. The CLI uses the checked-in manifest exclusively.
2. Provision the official FP32 model and tokenizer in a trusted, read-only local artifact directory. Verify the filenames, sizes, and digests using the standard-library admission command.

   ```bash
   python -I -B scripts/ai-model-smoke/smoke.py --admit-only \
     --artifact-dir /path/to/offline-e5-small-fd1525a9
   ```

3. After review of the admission receipt, use a fresh CPython 3.13.5 Windows AMD64 environment with the GIL enabled. Follow the [offline wheel procedure](#offline-wheel-procedure) for the 23-package runtime closure.
4. In the approved single slot, run from the candidate worktree root in PowerShell. The example keeps the artifact directory, environment, and receipt on C:.

   ~~~powershell
   $slotRoot = 'C:\TutorNET-T13-Smoke'
   $slotPython = Join-Path $slotRoot '.venv\Scripts\python.exe'
   $artifacts = Join-Path $slotRoot 'artifacts'
   $receipt = Join-Path $slotRoot 'cpu-receipt.json'
   & $slotPython -I -B scripts/ai-model-smoke/smoke.py --run-cpu --artifact-dir $artifacts --max-seq-len 256 --threads 2 --warmup-runs 2 --measured-runs 10 --receipt-out $receipt
   ~~~

   The CPU path hashes size-bounded immutable byte snapshots and loads those same bytes. The two files total 487,351,240 bytes (about 465 MiB). Allow for ORT model loading, working tensors, and wheel/venv storage when sizing the slot. Record available RAM and free disk before execution, then measure peak process working set and disk usage during the slot. The Windows runner may report a null peak RSS, so capture peak working set from Windows process metrics.

Keep runtime evidence separate from source control. The sanitized CPU, timing/provenance, and
artifact-inventory receipts for the E-AI-01 run on source commit
`9bd0f9b3db18de6c32a7a5d2a0ed123f401bd499` are retained in the execution record.
The offline unit checks exercise fixture behavior. The real CPU receipt records aggregate model
results without raw inputs, vectors, or host paths.

## Offline wheel procedure

The exact Tokenizers 0.21.4 Windows x64 wheel has no bundled license or notice file. Its
PyPI metadata and the [versioned Apache-2.0 license](https://github.com/huggingface/tokenizers/blob/v0.21.4/LICENSE)
were reviewed for the private local smoke. The wheel and other runtime artifacts stay out of this
change. Redistribution requires a separate notice and compliance review.

The Windows lock lists one wheel and SHA-256 per package. The dependency closure comes from each selected wheel's SHA-256-verified PyPI Core Metadata sidecar, with Windows and Python markers evaluated and extras disabled. The declared license labels are for review. Inventory the wheel license and bundled notices when the admitted slot provisions the actual files. Tokenizers requires Hugging Face Hub and its HTTP dependencies even though this runner only loads local bytes. Run the slot with network access disabled.

The preparation host used Windows AMD64, CPython 3.13.5 (`6cb20a2`, MSC 1943), and the matching bundled pip 25.1.1 (MIT). Recheck these SHA-256 values before creating the venv.

| File | SHA-256 |
|---|---|
| `C:\Python313\python.exe` | `5341746f92483a93e44c313de830f2fba2956f0759094404a16b2fed06c9a2ed` |
| `C:\Python313\python313.dll` | `0565965617d94274d7f2c2958d0bef33392cd9d2f346f99d8e1bedbdf264ee85` |
| `ensurepip\_bundled\pip-25.1.1-py3-none-any.whl` | `2913a38a2abf4ea6b64ab507bd9e967f3b53dc1ede74b01b0931e1ce548751af` |

Confirm the x64 Visual C++ runtime is available for ONNX Runtime. The preparation host reported `vcruntime140.dll`, `vcruntime140_1.dll`, and `msvcp140.dll` version `14.51.36231.0`. Record the slot host DLL versions and hashes.

After review of the exact candidate, approval of one slot, and wheelhouse filename and SHA-256 readback against the lock, run the following from the candidate worktree. Keep the wheelhouse outside the repo. The pip report records the installed artifact hashes and distribution metadata. Keep reports with local evidence because they can contain absolute paths.

~~~powershell
$slotRoot = 'C:\TutorNET-T13-Smoke'
$basePython = 'C:\Python313\python.exe'
$venv = Join-Path $slotRoot '.venv'
$wheelhouse = Join-Path $slotRoot 'wheelhouse'
$lock = 'scripts/ai-model-smoke/requirements-win-amd64-cp313.lock.txt'
if (Test-Path -LiteralPath $venv) { throw 'The slot requires a fresh venv' }
& $basePython -I -B -m venv $venv
if ($LASTEXITCODE) { throw 'venv creation failed' }
$slotPython = Join-Path $venv 'Scripts\python.exe'
& $slotPython -I -B -m pip --isolated --disable-pip-version-check --no-cache-dir install --no-index --only-binary=:all: --require-hashes --find-links $wheelhouse --report (Join-Path $slotRoot 'pip-install.json') -r $lock
if ($LASTEXITCODE) { throw 'Locked wheel installation failed' }
& $slotPython -I -B -m pip --isolated --disable-pip-version-check check
if ($LASTEXITCODE) { throw 'Installed dependencies failed pip check' }
& $slotPython -I -B -m pip --isolated --disable-pip-version-check inspect --local | Set-Content -Encoding utf8 (Join-Path $slotRoot 'pip-inspect.json')
if ($LASTEXITCODE) { throw 'Failed to record installed metadata' }
& $slotPython -I -B -c "import json, sys, numpy, onnxruntime as ort, tokenizers; print(json.dumps(dict(python=sys.version, numpy=numpy.__version__, onnxruntime=ort.__version__, tokenizers=tokenizers.__version__, ort_build=ort.get_build_info(), available_providers=ort.get_available_providers())))" | Set-Content -Encoding utf8 (Join-Path $slotRoot 'runtime.json')
if ($LASTEXITCODE) { throw 'Runtime import or provenance check failed' }
~~~

The wheel lock is based on publisher metadata. The wheel bytes, installed native runtime, and CPU smoke still require verification in the approved slot.


## Local owner ranking pilot

Use the helper only with trusted, already eligibility-filtered synthetic facts. The owner of the integration must establish authorization and eligibility outside this helper. A caller-supplied flag or request payload is insufficient evidence on its own. Production authentication and candidate selection are outside this pilot.

From this directory on the Python module search path, load one admitted local encoder with `smoke.load_e5_encoder(artifact_dir)`. Pass its `embed` method to:

~~~python
from ranking import OwnerCandidate, rank_owner_candidates

result = rank_owner_candidates(
    owner_id=verified_owner_id,
    authorized=verified_owner_authorization,
    query=synthetic_query,
    candidates=trusted_candidates,  # list[OwnerCandidate(candidate_id, owner_id, passage, eligible)]
    embed=encoder.embed,
)
~~~

The helper accepts one to sixteen candidates. Every row must have the exact owner ID, true eligibility, a unique opaque candidate ID, and bounded text. Invalid facts or an unavailable encoder raise `SmokeError`; there is no fallback score or partial ranking. The successful result contains the pinned model ID and revision, availability, the original candidate IDs in baseline order, and the same IDs sorted by descending cosine then ascending exact ID. Unit tests inject fixture vectors to exercise ranking behavior; their values are not model evidence.

After admission of a separate real-runtime slot, run from the repository root using the existing hash-locked environment:

~~~powershell
& $slotPython -I -B scripts/ai-model-smoke/tests/ranking_runtime.py --artifact-dir $artifacts
~~~

This explicit selector reuses the admitted E5 encoder and checks both approved synthetic query variants against a fixed negative-first baseline. It emits aggregate similarities and synthetic IDs only. It stays out of default unittest discovery, and its result does not establish production owner authorization.

## Local E5 ranking through LangGraph

From an environment with the pinned T13 runtime and LangGraph 1.2.8, use the
selector with the already admitted artifact directory:

```powershell
python -B scripts/ai-model-smoke/graph_ranking.py --artifact-dir $artifacts
```

The graph checks scope and eligibility before loading the existing E5 encoder.
The synthetic selector exits successfully only when it observes E5 scoring and
ranks the positive passage first. Without an artifact directory it reports
`UNCONFIGURED`. An admission failure reports `FALLBACK` and a stable error code.
The receipt excludes passages, queries, owner identifiers, paths, and vectors.
The run stops at the review boundary and reports Qwen inference as `NOT_RUN`.
