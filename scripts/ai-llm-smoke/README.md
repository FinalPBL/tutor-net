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

Add `--telemetry` to emit only `schemas/telemetry.v1.schema.json` metadata: outcome, fallback flag, and input/output byte counts. It validates the full structured result against the evidence first, then derives outcome/fallback status from validated fallback provenance. Token counts and provider cost are `null` because this pilot has no provider adapter. No prompt, evidence value, completion text, provider ID, or credential is emitted as telemetry.

## Privacy, cost, and acceptance boundary

No prompt, user data, provider request, token count, or cost is collected by this pilot. The optional local telemetry summary counts bytes in the synthetic evidence and validated result files; token counts and provider cost remain unknown. Do not treat a model-supplied usage or cost field as trusted telemetry. A future approved adapter must emit only minimized counters and provider-reported usage/cost metadata, omit prompts, completions, credentials, and evidence values from logs, and label unavailable cost as unknown rather than zero.

Real T14 acceptance still needs an ADR assigning the business owner and service boundary, an explicit local-versus-hosted decision, approved provider entitlement/credential source and budget cap (or a local model resource/license admission), timeout/retry policy, privacy/retention review, and independent quality/safety evaluation. This pilot supplies none of those decisions and is not an inference or production-readiness receipt.
