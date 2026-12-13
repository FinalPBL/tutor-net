# AI LangGraph smoke

This is an internal, offline LangGraph orchestration contract. It is not an API,
production authorization layer, deployed workflow, or real inference integration.
`requirements.txt` pins the actual graph engine (`langgraph==1.2.8`); transitive
dependencies are not fully locked.

## Run without installing

Use an environment that already has the pinned engine:

```powershell
python -B -m unittest discover -s scripts/ai-langgraph-smoke -v
python -B scripts/ai-langgraph-smoke/smoke.py
```

The graph/checkpointer execute for real. Test adapters and the standalone smoke's
retrieval source are deterministic synthetic doubles. The CLI prints a minimized
`tutornet.ai-langgraph-run-receipt.v1` fixture receipt: it identifies LangGraph
execution and the in-memory checkpoint backend, labels adapters as injected, and
does not assert inference. The fixture line explicitly reports
`actual_inference=NOT_RUN`. The reusable `run_harness` accepts the typed context
and state plus the existing adapter seams; its receipt never calls injected code
real inference just because a callable was supplied. No ONNX encoder, llama.cpp
process, hosted model, provider, credential, or network call is used here.

## Graph and data boundary

The compiled `StateGraph` routes through actor validation, source/query validation,
owner-scoped retrieval, evidence eligibility, scoring, structured explanation
verification, and a review interrupt. Missing facts, duplicate IDs, cross-owner
facts, source mismatch, and ineligible-only responses stop before the ranker.
Owner and source IDs in retrieval records are checked in the retrieval node and
removed before records enter checkpoint state. The state contains bounded
candidate facts, scores, verified explanations, and outcome receipts; tenant ID,
actor ID, run ID, access tokens, and adapter objects stay in trusted runtime
context. The runner also allowlists the three caller input fields before invoking
LangGraph, so extra caller-supplied identity, state, or token keys are discarded.

Scoring and explanation use private injected callable protocols. Scoring output
must contain exactly one finite bounded score per eligible candidate; results are
sorted deterministically. The scorer receives `authorized=True` only after the
trusted owner context and evidence eligibility checks pass. Missing/unavailable/timeout scoring uses a labeled
`rule_fallback` receipt with a stable candidate-ID order. This is a deterministic
baseline, not evidence of recommendation relevance. Explanation claims must cite
the exact typed subject, grade, or delivery-mode fact for an eligible candidate.
Missing/unavailable/timeout or malformed explanations use a structured
`deterministic-v1` fallback with an explicit reason. Unexpected adapter errors
propagate rather than being converted to success.

`OwnedGraphRunner.start` binds trusted tenant, actor, run, thread, and namespace
before invoking LangGraph. `resume` consumes that exact binding once before the
graph can read or expose checkpoint state. A mismatched owner or stale second
decision fails with the same sanitized error. The in-memory owner index and
LangGraph `InMemorySaver` are test-only; production needs a durable atomic owner
index coupled to checkpoint access.

## T13/T14 integration boundary

The T13 ranking pilot is frozen at `c61fa06ecb4a929c4a9db2a823bd7b2b7c804690`
(child of `9bd0f9b3db18de6c32a7a5d2a0ed123f401bd499`). `T13RankingAdapter`
implements its exact private call boundary:
`rank_owner_candidates(owner_id=..., authorized=True, query=..., candidates=...,
embed=...)`. It constructs T13's own `OwnerCandidate(candidate_id, owner_id,
passage, eligible)` records, caps to T13's 16-item limit, and verifies/maps the
returned model ID, revision, baseline IDs, availability, and cosine ranks into
the graph score receipt. For later, separately admitted inference, a trusted
caller can construct it with `smoke.load_e5_encoder(artifact_dir)`'s returned
encoder and `encoder.embed`, plus `ranking.rank_owner_candidates` and
`ranking.OwnerCandidate`. The adapter is dependency-injected because these T13
modules are not in this T15 tree; this change neither copies them nor loads the
encoder. The standalone T13 CPU receipt is provenance evidence, not a scoring
adapter.

The latest inspected T14 process callable is `run_local_cpu(runtime_archive,
executable, model, *, evidence=None, runner=None) -> dict` in the separate T14
worktree at `cbfcf37bbfc070f6a6d0d6700c7edbd5d4bf9fa4`. Its strict validator
accepts T14 `tutornet.ai-llm-explanation.v1` output against its source-fact
document. `map_t14_result_to_t15` records a proposed mapping after that validator
returns: each input evidence ID must be the stable T15 key
`<candidate_id>:<field>` (within T14's 80-character safe-ID bound), and a trusted
in-process binding must match that key, the authorized owner, and T15 field.
The cited T14 field/value must equal the same typed field on a candidate in the
ranked set. Every claim citation must resolve to exactly one candidate and field;
missing, mixed, unranked, mismatched, or malformed citations use the graph's
existing `INVALID_OUTPUT` fallback. T14's validated deterministic fallback maps
bounded unavailable/deadline/invalid reasons to T15's existing
`UNAVAILABLE`/`TIMEOUT`/`INVALID_OUTPUT` fallback. Owner and candidate identity
come from trusted caller context, never model output.

**Required T15 candidate claim coverage:** every ranked candidate must have
bound and cited `subject`, `grade`, and `delivery_mode` claims. These are
required nonempty fields in T15's eligible-candidate type. T14's evidence list
and claim list may omit a field under its own contract; that optionality remains
valid for standalone T14 use, but such partial output cannot map into a complete
T15 candidate claim set and fails closed here. Non-ranked candidates do not
require mapped claims. T15 allowlists caller input keys, so caller-supplied
claims never become graph evidence or checkpoint state.

This mapping is tested with synthetic validator/result fixtures only; it is not
a frozen production adapter contract. Current T14 evidence validation accepts
only `tutornet.synthetic.v1` and `UNVERIFIED_SYNTHETIC`, not real authorized
owner data. No T14 process, model, or fixture-success path is run here.
Independent source review is required for the stable-ID convention, field
bindings, and fallback mapping before integration. The T14 runtime receipt must
not be converted into a graph acceptance receipt.

The pinned T14 completion adapter at `b4ffb4e94acd74efac8c9b7c80a803de73c9fac8`
uses fixed evidence IDs `e1`, `e2`, and `e3`, fixed values mathematics/8/online,
and a pinned completion-schema digest. `T14CompletionAdapter` accepts this only
for one authorized ranked candidate, aliases those three IDs to its stable
candidate ID and required fields, and checks the T14 envelope plus runtime,
model, executable, and schema SHA-256 values before mapping. A second candidate,
different value set, malformed result, or digest mismatch fails closed. This
fixed completion schema cannot represent arbitrary candidate IDs or field
values; multi-candidate integration needs a separately reviewed schema/adapter
contract.

The T13 bridge requires the frozen E5 model ID and revision returned by
`rank_owner_candidates`. T13's own encoder loader verifies its pinned model and
tokenizer artifacts. This fixture run does not load the encoder or observe those
artifact bytes. Both T13 ranking and T14 completion are injected test callables;
the graph engine runs for real, while model inference remains `NOT_RUN`.

## Test meaning

Offline unit tests run the real installed LangGraph engine and real in-memory
checkpoint/resume routing, but inject synthetic retrieval/ranking/explanation
doubles, including a synthetic callable at the T13 signature. Tests label those
outputs as injected adapters; they are not model results. `test_harness.py`
verifies the minimized fixture receipt and confirms it does not include tenant,
actor, run, thread, or candidate identifiers. The prior 27/27 test receipt
remains fixture evidence; this harness does not upgrade it to a T13/T14 result.
Coverage includes invalid actor/source, unavailable/empty retrieval,
oversized and malformed/duplicate/cross-owner evidence, eligibility-before-score,
timeout and malformed-output fallbacks, owner-matched approval/rejection,
tenant/actor/run/namespace mismatch, and stale resume rejection before checkpoint
reads. Passing tests establish only this internal orchestration boundary. They do
not establish T13 model quality, T14 generation, real inference, persistent
checkpoint security, application integration, or production authorization.
