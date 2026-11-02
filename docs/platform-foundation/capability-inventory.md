# Backend Platform Capability Inventory

**Evidence:** source and tests in `spring-backend-microservice-template/`, checked during this inventory. The source tree contains 74 platform Java files and 24 platform tests. This is a source inventory, not a claim that every optional runtime integration has been exercised.

## Capability and adoption matrix

| Area | Classification | Verified behavior | Adoption guidance |
|---|---|---|---|
| IDs, UTC `Clock`, request context | Core | UUID generator, injectable UTC clock, request/correlation context and outbound HTTP propagation | Reuse the provided beans; do not add parallel abstractions. |
| REST errors and validation | Core | RFC 9457 `ProblemDetail`, centralized exception mapping, field violations and validation starter | Use the shared factory/handler; keep errors free of internal exception details. |
| Inbound security | Core foundation; mode is configurable | `DENY_ALL` default, JWT resource-server mode, local/test-only `PERMIT_ALL`, actor provider, security errors and headers | A service must explicitly select and validate its deployment mode. Outbound service credentials remain foundation-only. |
| Outbound HTTP | Core | Configured `RestClient`, timeouts, request-context propagation and remote `ProblemDetail` mapping | Use the platform bean from an outbound adapter. Resilience and S2S credentials require service-specific choices. |
| Logging, metrics, tracing | Core | Structured platform events, sanitization helpers, access/slow-request logging, Micrometer/Prometheus and tracing bridge | Reuse shared logging and telemetry. Review sensitive metadata at every logging boundary. |
| Async and scheduling | Core infrastructure | Bounded context-propagating executor and scheduling support | Use the configured executor and scheduler; avoid unmanaged threads. |
| Resilience / circuit breaker | Foundation-only | Resilience4j circuit-breaker executor and configuration are present | Apply selectively to failure-prone integrations; do not blanket-wrap calls. |
| ETag / optimistic concurrency | Foundation-only | Numeric ETag parsing and precondition exceptions are reusable; controllers and aggregate versions are service-owned | Wire only where the service's resource version contract requires it. |
| Kafka and event envelope | Optional | Envelope/factory and publisher/error handling exist behind the Kafka capability flag | Define each service's event schema, topic, consumer and operational policy separately. |
| Transactional outbox | Optional | Transactional persistence, claim-token/lease fencing, retries, dead-letter state and raw-payload publication | Enable only for reliable event publication coupled to a local database transaction. Delivery is at-least-once, not exactly-once. |
| Inbox deduplication | Optional | Consumer/event ID uniqueness and `executeOnce` persistence are available behind the Inbox flag | Enable only where consumer-side deduplication is needed; database rollback behavior was not verified in this environment. |
| REST idempotency | Optional | Database-backed, explicitly annotated MVC operation replay with bounded body/response capture | Enable and annotate safe operations only; an `Idempotency-Key` header alone has no effect. Oversized responses are delivered but not persisted for replay. |
| Cache / Redis | Optional | Caffeine/Redis cache configuration is gated by `platform.cache.enabled` | Enable for a measured service use case; define its own cache keys and invalidation behavior. |
| Client log ingestion | Optional capability; enabled by the template's default property | Bounded batch DTO, endpoint-local request-body limit, sanitization, timestamp normalization, async logging and rate limiter | Decide explicitly whether to expose it. It inherits inbound security; configure rate-limit and privacy policy per service. |
| Startup validation and core Flyway | Core | Startup configuration checks and core migration; optional migrations/entities are property-gated | Preserve fail-fast validation and keep optional schemas disabled when the feature is not adopted. |
| WebSocket, CQRS, outbound OAuth client | Foundation or placeholder only | Dependencies/packages or extension points exist; no general-purpose implementation is provided | Do not describe these as ready-to-use capabilities. Add only behind service requirements and applicable architecture decisions. |

## Optional configuration defaults

These are the defaults in the template's `application.yml`; service profiles may override them.

| Property | Template default |
|---|---:|
| `platform.cache.enabled` | `false` |
| `platform.idempotency.enabled` | `false` |
| `platform.messaging.kafka.enabled` | `false` |
| `platform.messaging.outbox.enabled` | `false` |
| `platform.messaging.inbox.enabled` | `false` |
| `platform.observability.client-logging.enabled` | `true` |

An enabled service capability may require infrastructure, credentials, migrations, and service-specific wiring. A declared default is not evidence that the full runtime dependency is available or production-ready.

## Test evidence

The platform tests cover focused behavior including API/security errors, context propagation, sanitizer behavior, HTTP client configuration, capability activation, cache, idempotency, Kafka envelope/publishing, outbox persistence/publishing, and inbox service logic. The repository's [verification guide](../../spring-backend-microservice-template/docs/testing/verification.md) specifies `.\mvnw.cmd -U -B -ntp clean verify`; the previous run passed 135 tests, while six Docker-backed migration tests were skipped because Docker was unavailable. That result does not verify live Kafka/Redis integration or production application-context wiring.

## Documentation notes

- The canonical capability map and feature-specific docs linked from the [index](README.md) remain the implementation references.
- The dedicated [idempotency guide](../../spring-backend-microservice-template/docs/api/idempotency.md) says the capability is enabled whenever the platform runs, conflicting with its own `enabled=false` default and source-level conditional activation. The filter is optional and its use is opt-in per annotated operation.
- The `EventEnvelope` source contains `eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, `traceId`, `correlationId`, `causationId`, and `payload`. Older field lists in the capability map are stale; use the source shape.
- The Inbox-specific guide path referenced by some template navigation does not exist in the current tree. The capability map and source/tests remain the available references.
