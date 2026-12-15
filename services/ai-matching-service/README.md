# Spring Backend Microservice Template

Business-free Spring Boot 4.1 / Java 21 foundation for a backend microservice. It supplies
reusable technical infrastructure, not TutorNET or other business-domain code.

## Start here

1. Read [`AGENTS.md`](AGENTS.md) before making automated or AI-assisted changes.
2. Read the [documentation entry point](docs/00-start-here/README.md),
   [capability map](docs/00-start-here/template-capability-map.md), and
   [anti-duplication index](docs/00-start-here/do-not-reimplement.md).
3. Use the code-placement matrix before adding code.

## Direct-following Matching decision (local candidate)

The approved optional Social Graph signal only breaks ties between candidates that
already pass the existing Matching eligibility checks. In baseline matching,
those eligibility peers have equal rank; tutor ID remains the
final stable tie-break. No new eligibility reason or relationship data is returned.
The existing `rankKey` string array records generic secondary priority when a
complete signal is applied; unavailable signals retain the original keys/order.

`matching.social-graph-tie-break-enabled` defaults to `false` and
`matching.social-graph-base-url` defaults to empty. This candidate does not enable
deployment or a Gateway route. Both explicit enablement and a trusted service
origin are required before a lookup can occur. The outbound adapter reuses the
platform HTTP client and its timeouts; it only reads the bearer-scoped
`GET /api/v1/me/following?page=...&size=100` contract.

Before Search, opportunity-based Matching checks the requested ID against
Marketplace detail and requires a canonical LEARNER JWT subject equal to
Marketplace's authoritative `learnerUserId`. Only an OPEN opportunity may
proceed to Search, the optional following lookup or ranking. Marketplace detail
GET itself does not enforce ownership. Both opportunity-detail adapters require
its published updatedAt date-time as an observed field. It supplies no
freshness, ordering or cross-service version guarantee.

The graph signal is all-or-nothing: at most ten pages of 100 unique canonical UUIDs,
16 KiB per response page, strict page metadata and JSON validation, no partial set
on failure, duplicate IDs, redirect/non-200 status, invalid or incomplete pages,
or the page bound. No graph data, bearer token, user interests, or raw dependency
errors are logged or added to the response. This is a secondary preference only;
it cannot restore an ineligible candidate. Existing hard eligibility limitations
and Search freshness/coverage limitations remain unchanged.

The later Assistant internal tool may reuse the outbound port and deterministic
ranking semantics. Its owned-opportunity authorization, typed outcomes and shared
validated criteria require their own implementation; this slice adds none of them.

## Opt-in local E5 ranking

The existing recommendation endpoint can use the pinned local E5 graph to order
already eligible tutors. Start `scripts/ai-model-smoke/local_ranker.py
--artifact-dir <admitted-artifacts> --port <port>` in the approved offline E5 and
LangGraph environment. Set `MATCHING_LOCAL_E5_PORT` to that port on the Matching
service in the same network namespace. Port 0, the default, disables model use.

The service sends the opportunity title, eligible public bios and matching
criteria only for an authenticated learner who owns the open opportunity. The
Marketplace response must identify the requested opportunity and supply the
matching criteria for an open opportunity. Matching requires a complete
Search page 0 with explicit metadata and unique canonical tutor IDs. Search
offset pagination has no frozen cross-page snapshot, so partial or malformed
coverage returns HTTP 503 before eligibility or ranking. A complete empty
page is a valid no-match result. Observed sources do not verify freshness.

The model ranks two to one hundred eligible public bios from that complete
page. The loopback worker runs bounded batches through the real E5 graph and
combines the cosine scores before applying the caller's result limit. It
compares scores at six decimal places and returns only the pinned revision and
groups of tied candidate ordinals. Following and tutor ID break semantic ties.
A verified result adds model positions to `rankKey` and `e5Revision` to
`sourceRevisions`. If the configured model cannot rank the full eligible
pool, the baseline remains available and reports `E5_RANKING_UNAVAILABLE`.

## Assistant read-only use case and HTTP binding

The internal Assistant slice adds a typed, read-only application boundary
(`AssistantTutorRecommendations` / `AssistantTutorRecommendationUseCase`) inside
`services/ai-matching-service`. The
[Assistant v1 HTTP contract](../../contracts/openapi/ai-matching/assistant-v1.yaml)
defines the protected POST. The controller is disabled by default through
`ASSISTANT_HTTP_ENABLED`. Activation requires the approved Gateway bearer relay,
the first-party Identity learner scope `ai.assistant.recommend`, JWT security mode,
and configured issuer and Assistant audience. Tokens issued before the scope grant
require normal login or refresh.

- **Strict modes:** sealed `AssistantTutorRequest` permits only `QUESTION`
  (`selectedOpportunityId`, `question`, `externalProviderConsent`, explicit
  `useSelectedCriteriaOnly` opt-in) and `CRITERIA` (`subjectId`, `gradeId`,
  `deliveryMode`).
- **Auth & ownership gate before downstream:** requires an authenticated `LEARNER` JWT
  with canonical UUID subject and configured `matching.assistant.jwt-audience` (empty by
  default, failing closed as `503`). Owner mode executes one Marketplace
  `GET /api/v1/opportunities/{id}` and enforces `learnerUserId == jwt.sub` (`403`) and
  `status == OPEN` (`409`) before any parser, Search, or Social Graph access.
  `GET /api/v1/opportunities/mine` is isolated to the read-only chooser method
  (`listSelectableOpportunities`) and never invokes Search or Social Graph.
- **Shared eligibility & ranking:** both `MatchingService` and
  `AssistantTutorRecommendationUseCase` delegate hard eligibility, reason construction,
  and deterministic optional following tie-break ranking to `domain.MatchingEvaluator`.
- **Parser default off & narrowing only:** `matching.assistant.question-parser-enabled`
  and `matching.assistant.external-parser-egress-approved` default to `false`. Free-text
  questions are never silently ignored; disabled/unsupported/loosening/incompatible
  constraints return `CLARIFICATION_REQUIRED` with zero Search or Graph calls. Parsed
  preferences may only narrow authoritative values (for example `BOTH` to `ONLINE`),
  never loosen a stored opportunity.
- **Opt-in local Qwen parser:** with an admitted local CPU slot, start
  `python scripts/ai-llm-smoke/question_parser.py --runtime-archive <archive>
  --executable <llama-completion.exe> --model <gguf> --port <port>` using the T14 pins.
  Set `ASSISTANT_QUESTION_PARSER_ENABLED=true` and `ASSISTANT_LOCAL_QWEN_PORT` to the
  loopback port on the same host. The worker only passes allowlisted English and
  Vietnamese delivery-mode phrases and the owner-verified opportunity's delivery
  mode to the model. It requires a typed preference and exact evidence from both
  inputs. Java checks the returned opportunity mode and rechecks narrowing.
  Other questions, unavailable inference, and unsupported
  constraints require clarification. The local path sends no identity, opportunity IDs,
  credentials, or external requests. Run the worker and Matching service from the
  same revision so their internal request and response fields agree.
- **Standalone ephemeral criteria:** `CRITERIA` mode validates `{subjectId, gradeId,
  deliveryMode}`, performs no Marketplace read or persistence write, and queries Search
  with shared eligibility/ranking.
- **Typed outcomes & status distinction:** `MATCHES` and `NO_MATCHES` require a
  complete Search snapshot. An expired, drifting, invalid or oversized snapshot
  returns `UNAVAILABLE` (`503`) before any following lookup or candidate ranking.
  The use case also returns `CLARIFICATION_REQUIRED`,
  while keeping `401` (`AssistantAuthenticationRequiredException`), `403`
  (`AssistantAccessDeniedException`), `409` (`AssistantOpportunityConflictException`),
  and `503` distinct.

The existing `MatchingController` now depends on the inbound
`MatchingRecommendations` port. `MatchingService` retains eligibility, response
construction and deterministic ordering and depends on `MatchingInputs` only.
`HttpMatchingInputs` implements the Marketplace/Search HTTP reads, existing learner
authorization and optional owner-gated following lookup; `FollowingLookup` isolates
the bounded Social Graph reader. HTTP-backed `MatchingServiceTest` moved to the
outbound HTTP test package with its original baseline assertions preserved. This
removes both the legacy application-layer HTTP/security/config dependencies and
the additional dependencies introduced during the follow-signal WIP, without
changing or excluding the architecture checks.

Both Matching paths read Search's authenticated `GET /api/v1/search/tutors/snapshot`
with the same filters and bearer on each request. Matching requires exactly the
reported frozen total of strictly ascending canonical tutor IDs and a terminal
null cursor. The traversal is bounded to four 100-item requests, 4 MiB of aggregate
response bytes and a 60-second acceptance window. Search availability includes its
PIT configuration. A complete PIT describes the index view. Upstream owner-data
freshness is `UNKNOWN`. Deterministic hard eligibility still runs over the complete
pool. Legacy E5 ranking retains its existing 100-passage limit and uses the existing
deterministic fallback when the eligible pool exceeds that limit.

The local journey script's offset-page candidate check predates PIT consumption.
Use it for model-backed acceptance only once the entire consumed candidate pool
can be verified against authorized synthetic data.

## Verify

```cmd
.\mvnw.cmd --version
.\mvnw.cmd -U -B -ntp clean verify
```

Docker is required for Testcontainers integration execution. The migration integration baseline
uses `postgres:18-alpine`; if Docker is unavailable, report that integration verification as
`NOT_RUN`, never as a pass.

## Technical baseline

- Java 21 source target; Spring Boot 4.1.1
- PostgreSQL + Flyway + JPA/Hibernate validation
- inbound JWT resource-server foundation; outbound service-to-service OAuth2 client credentials
  are **FOUNDATION_ONLY** until an actual IdP registration, audience, and scopes exist
- RFC 9457 `ProblemDetail`, request context/MDC, structured logs, metrics/tracing
- CORE TEMPLATE: logging, exception handling, security foundation, request context, validation, configuration, observability, REST conventions, async/scheduling, ETags
- OPTIONAL CAPABILITIES: Idempotency (`platform.idempotency.enabled=true`), Outbox (`platform.messaging.outbox.enabled=true`), Inbox (`platform.messaging.inbox.enabled=true`), Cache (`platform.cache.enabled=true`), Kafka (`platform.messaging.kafka.enabled=true`), Client Log Ingestion (`platform.observability.client-logging.enabled=true`). Core migration (`db/migration/core/V1__init_core.sql`) applies by default; optional database tables (`platform_idempotency_record`, `platform_outbox_event`, `platform_inbox_event`), Spring beans, and JPA entities are loaded and created ONLY when their respective capabilities are enabled (`db/migration/optional/*`).

## Important contracts

- The template's transactional outbox is **at-least-once**, never exactly-once. Its publisher
  preserves raw stored event JSON and fences claims with a token/lease.
- REST idempotency is provisioned platform infrastructure but applies only to operations annotated
  with `@IdempotentOperation`; an `Idempotency-Key` alone does not alter arbitrary mutations.
  See [`docs/api/idempotency.md`](docs/api/idempotency.md).
- Idempotency is not optimistic concurrency. `VersionEtag` is a reusable utility; services own
  their resource/version wiring. See REST conventions.
- Trust proxy forwarding only through deployment/server configuration; application code does not
  trust raw `X-Forwarded-For` as client identity.

- CQRS is a future-service convention, not template runtime infrastructure: where justified it is logical command/query separation using the same service-owned PostgreSQL database. It does not imply separate stores, Kafka, CDC, Event Sourcing, or Outbox. See [`docs/architecture/cqrs.md`](docs/architecture/cqrs.md).

## Local development

Use [`compose.yaml`](compose.yaml) for local infrastructure if appropriate:

```cmd
docker compose up -d
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
```

Do not commit secrets. Copy [`.env.example`](.env.example) only for local use.

## Contributions

Follow [`CONTRIBUTING.md`](CONTRIBUTING.md). In particular: search/reuse before creating a
capability, retain architecture boundaries, add forward Flyway migrations for applied databases,
update source-anchored docs, and run the complete verification gate before requesting review.
