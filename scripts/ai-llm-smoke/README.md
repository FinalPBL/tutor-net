# AI-D / T14 provider-neutral contract smoke

This is an offline contract pilot under `scripts/ai-llm-smoke/`. It does not call a model, select a provider, expose a route, or implement a business service. It uses only synthetic examples and Python's standard library.

## Contract

- `schemas/evidence.v1.schema.json` admits only explicitly synthetic, versioned evidence records for `subject`, `grade`, and `deliveryMode`, attributed to `opportunity`, `profile`, or `search` with an opaque revision token. Every record is marked `UNVERIFIED_SYNTHETIC`; its source/revision is not authenticated by an owner resolver. This fixture boundary is not production authentication or proof of source integrity. A future production path must obtain source and revision from an authenticated owner resolver. It rejects private messages, identity attributes, prompt text, and all unlisted properties. Raw user prompts are not an input to this pilot.
- `schemas/extraction.v1.schema.json` defines a separately versioned, bounded typed extraction with evidence references.
- `schemas/explanation.v1.schema.json` embeds that extraction schema and defines typed claims. Each extracted value and each claim must cite an admitted evidence ID with the same field and value. The model-shaped response contains no free-form claim text, actions, tool calls, eligibility decisions, or numeric score. A caller can render the validated structured values with a separately reviewed localized presentation.
- Vietnamese (`vi`) and English (`en`) are allowed output locales. The contract constrains the locale tag; it does not claim language-quality evaluation.
- This pilot intentionally permits only synthetic vocabulary values (four sample subjects, grades 1–12, and three delivery modes) so instructions embedded in a value cannot pass as an allowed evidence fact. These vocabularies are smoke-only, not production taxonomy.
- Invalid output, provider unavailability, and deadline exhaustion have explicit fallback reasons. Fallback output is generated deterministically from sorted evidence and must exactly match its declared `deterministic-v1` provenance.

The validator applies stricter semantic checks than the JSON Schemas alone: known evidence references, value-to-field grounding, duplicate-ID rejection, exact fallback provenance, unique bounded lists, a 40-record cap, a 64 KiB CLI input limit, and a 32-level JSON nesting limit. Excessive nesting and parser recursion errors become bounded contract errors. Unknown fields fail closed, including prompt-injection text or privileged-tool-shaped output.

## Offline use

```powershell
python -I -B -m unittest discover -s scripts/ai-llm-smoke/tests -p 'test_*.py' -v
python -I -B scripts/ai-llm-smoke/smoke.py --fallback --evidence path\to\synthetic-evidence.json --language vi --reason PROVIDER_UNAVAILABLE
python -I -B scripts/ai-llm-smoke/smoke.py --validate --evidence path\to\synthetic-evidence.json --result path\to\candidate.json
```

Validation errors return exit code 2 and print a bounded diagnostic without echoing input content. The CLI performs no network or filesystem writes.

## Deferred local runtime receipt

After a separately authorized, synthetic-only local run has produced a candidate JSON file, `--runtime-receipt` can hash the already-present runtime archive and model file, check both against the pinned llama.cpp b13040 CPU ZIP and Qwen3-0.6B Q8_0 SHA-256 values, then validate the candidate against the synthetic evidence. It emits only the receipt schema version, measured artifact digests, fixed expected limits (context 512, output 192 tokens, temperature 0, seed 0, network/tools disabled), elapsed milliseconds, byte counts, validated explanation schema version or a bounded rejection code. Invalid candidates and malformed JSON are not echoed. Files over the existing 64 KiB bound or invalid elapsed values fail closed.

```powershell
python -I -B scripts/ai-llm-smoke/smoke.py --runtime-receipt --evidence scripts/ai-llm-smoke/examples/evidence.v1.json --result C:\Temp\t14-candidate.json --runtime-artifact C:\Temp\llama-b13040-bin-win-cpu-x64.zip --model-artifact C:\Temp\Qwen3-0.6B-Q8_0.gguf --elapsed-ms 1234
```

This mode only reads and hashes the supplied files; it never launches llama.cpp, downloads files, or writes a receipt file. The fixed flags describe the intended smoke configuration and are not observed from a runtime process. `elapsed-ms` is supplied by the caller. Therefore this receipt validates the submitted artifact files and candidate but does not prove that the runtime process used those flags or produced that candidate. Tests use tiny mocked files and patched pins only; they do not execute a model.

## Explicit real-process selector

`local_cpu_adapter.py` is the sole real-process path. It requires both `--execute-local-cpu` and `T14_LOCAL_CPU_SLOT=admitted`; the variable is an accident guard, not production authentication. Leave the variable unset until a separate resource-slot admission. The adapter reads only the bundled fixed synthetic Vietnamese evidence, checks the runtime ZIP and GGUF against the pinned SHA-256 values, and confirms the selected `llama-cli.exe` matches the executable inside that ZIP before starting it. It never extracts, installs, or downloads files.

At invocation it uses the archive-pinned `llama-completion.exe` member (SHA-256 `6bdda6e59cad9e9ee09756829d7efbd4a72c00713f777180f9bca27464359b68`) for one non-interactive CPU run: 2 threads, context 512, output cap 192 tokens, temperature 0, seed 0, prompt echo disabled, conversation mode disabled, simple I/O, color and reasoning disabled, and a 90-second process deadline. The pinned `schemas/completion-output.v1.schema.json` is passed to llama.cpp's JSON-schema grammar option; host parsing and evidence grounding remain mandatory. The adapter removes only the exact completion end marker documented by this runtime's source. Any other extra output, output above 64 KiB, malformed JSON, unsupported fields, or ungrounded claims is rejected and replaced with the existing deterministic Vietnamese fallback. It captures stdout only; stderr and stdin are discarded. It does not accept arbitrary prompt/evidence arguments.

The first bounded completion process exited normally but produced incomplete JSON with 437 stdout bytes. A compact accepted rendering of the approved synthetic result is 476 bytes. That evidence does not establish that the token limit caused the incomplete output; the successor raises only `--predict` from 128 to 192 while preserving context, schema, fixture, and strict host validation. Treat this as a bounded candidate for a separately admitted run, not as a proven fix.

Only after a separate slot admission, with the already-present pinned artifacts extracted locally, the selector is:

```powershell
$env:T14_LOCAL_CPU_SLOT = 'admitted'
python -I -B scripts/ai-llm-smoke/local_cpu_adapter.py --execute-local-cpu --runtime-archive C:\Temp\llama-b13040-bin-win-cpu-x64.zip --runtime-executable C:\Temp\llama-b13040\llama-completion.exe --model C:\Temp\Qwen3-0.6B-Q8_0.gguf
```

The adapter emits one JSON envelope with `validatedModelOutput` populated only on acceptance, `deterministicFallback` populated only on failure, and a sanitized `receipt` containing actual archive/executable/model digests, redacted invocation arguments, exit code, elapsed time, stdout byte count, peak working set when Windows reports it, and an allowlisted `validationCode` (for example `INCOMPLETE_JSON`, `NON_JSON_OUTPUT`, `SCHEMA_MISMATCH`, or `GROUNDING_MISMATCH`). The code identifies only the validation stage; raw stdout, parser details, prompts, and evidence are never included. It never echoes raw model stdout on rejection. Offline tests mock the process call and use tiny synthetic artifacts; they never launch llama.cpp or load the model.

Add `--telemetry` to emit only `schemas/telemetry.v1.schema.json` metadata: outcome, fallback flag, and input/output byte counts. It validates the full structured result against the evidence first, then derives outcome/fallback status from validated fallback provenance. Token counts and provider cost are `null` because this pilot has no provider adapter. No prompt, evidence value, completion text, provider ID, or credential is emitted as telemetry.

## Privacy, cost, and acceptance boundary

No prompt, user data, provider request, token count, or cost is collected by this pilot. The optional local telemetry summary counts bytes in the synthetic evidence and validated result files; token counts and provider cost remain unknown. Do not treat a model-supplied usage or cost field as trusted telemetry. A future approved adapter must emit only minimized counters and provider-reported usage/cost metadata, omit prompts, completions, credentials, and evidence values from logs, and label unavailable cost as unknown rather than zero.

Real T14 acceptance still needs an ADR assigning the business owner and service boundary, an explicit local-versus-hosted decision, approved provider entitlement/credential source and budget cap (or a local model resource/license admission), timeout/retry policy, privacy/retention review, and independent quality/safety evaluation. This pilot supplies none of those decisions and is not an inference or production-readiness receipt.
