# Template Capability Map

**Source of truth**: generated from `src/main/java/com/company/microservice/platform/` and related source files.

Every capability listed here has been confirmed against the actual source.

---

## Capability Status Legend

| Status | Meaning |
|---|---|
| `MANDATORY` | Always active; cannot be disabled |
| `OPTIONAL` | Active when explicitly enabled via config property |
| `FOUNDATION_ONLY` | Code/schema exists; runtime feature requires service-specific wiring |
| `PLACEHOLDER` | Package exists but no reusable implementation yet |

---

## CAP-01: ID Generation

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Interface** | `IdGenerator` |
| **Implementation** | `RandomUuidGenerator` |
| **Source** | `platform/id/` |
| **Method** | `UUID nextId()` |
| **Config** | None (always active) |
| **When to use** | Any new entity/aggregate/event requiring a UUID |
| **When NOT to use** | DB-generated sequences for internal row IDs |

---

## CAP-02: UTC Clock

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Bean** | `Clock` resolved as `Clock.systemUTC()` in `TimeConfiguration` |
| **Configuration class** | `TimeConfiguration` — `platform/configuration/TimeConfiguration.java` |
| **Source semantics** | The bean is a system UTC clock, not a fixed test clock or a mock clock. It is the canonical source for `Instant.now(clock)` in the template. |
| **When to use** | All timestamp creation (`Instant.now(clock)`) |
| **When NOT to use** | Never use `Instant.now()` directly; always inject the `Clock` bean |
| **Why** | Deterministic in tests; all services agree on UTC timezone |

---

## CAP-03: Request Context

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Classes** | `RequestContext`, `RequestContextHolder`, `RequestContextFilter` |
| **Source** | `platform/context/`, `platform/web/RequestContextFilter.java` |
| **Fields** | `requestId`, `correlationId`, `traceId`, `spanId`, `actorId`, `locale` |
| **Access** | `RequestContextHolder.current()` → `Optional<RequestContext>` |
| **Propagation** | Outbound HTTP via `RestClientConfiguration` interceptor; includes request/correlation IDs and uses `RequestContextHolder.current()` for enrichment |
| **Headers in** | `X-Request-Id`, `X-Correlation-Id` |
| **Headers out** | `X-Request-Id`, `X-Correlation-Id` (via RestClient interceptor) |
| **Operational limitation** | The template tracks request metadata in-memory per thread; it does not define a cross-process request context store or a separate distributed-context implementation. |
| **When NOT to use** | Never create a second correlation/context holder |

---

## CAP-04: API Problem Detail (RFC 9457)

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Factory** | `ApiProblemFactory` — `platform/web/error/ApiProblemFactory.java` |
| **Handler** | `GlobalExceptionHandler` — `platform/web/error/GlobalExceptionHandler.java` |
| **Exceptions** | `InfrastructureException`, `ConfigurationException`, `PreconditionFailedException`, `PreconditionRequiredException`, `InvalidEtagException` |
| **Response type** | `ProblemDetail` (Spring standard) |
| **Extensions** | `code` field added to every problem |
| **When to use** | All API error responses |
| **When NOT to use** | Never write custom error envelopes |
| **Related doc** | `docs/api/problem-detail.md` |

---

## CAP-05: Inbound Security

| Field | Value |
|---|---|
| **Status** | MANDATORY (mode configurable) |
| **Configuration** | `SecurityConfiguration` — `platform/security/SecurityConfiguration.java` |
| **Properties** | `SecurityProperties` — `platform/configuration/SecurityProperties.java` |
| **Config prefix** | `platform.security` |
| **Modes** | `DENY_ALL` (default), `JWT`, `PERMIT_ALL` |
| **Key properties** | `platform.security.mode`, `platform.security.jwt-issuer-uri` |
| **Current actor** | `CurrentActorProvider` → `CurrentActor` (id, roles, authenticated flag) |
| **Auth errors** | RFC 9457 via `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler` |
| **Security headers** | `ApiSecurityHeadersFilter` (CSP, X-Frame-Options, etc.) |
| **Default** | `DENY_ALL` — all requests denied unless explicitly permitted |
| **Related doc** | `docs/security/security-baseline.md` |

---

## CAP-06: Outbound HTTP Client

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Bean** | `RestClient` (bean name: `platformRestClient`) |
| **Configuration** | `RestClientConfiguration` — `platform/httpclient/RestClientConfiguration.java` |
| **Properties** | `HttpClientProperties` — `platform/configuration/HttpClientProperties.java` |
| **Config prefix** | `platform.http-client` |
| **Key properties** | `platform.http-client.connect-timeout`, `platform.http-client.read-timeout` |
| **Defaults** | connect: 2s, read: 5s |
| **Features** | Correlation header propagation, RFC 9457 error mapping via `RemoteServiceException` |
| **Exception** | `RemoteServiceException(HttpStatusCode, ProblemDetail)` |
| **When to use** | All outbound HTTP calls from adapter.out.http |
| **When NOT to use** | Never create a second `RestClient` without justification |
| **Related doc** | `docs/api/outbound-http.md` |

---

## CAP-07: Resilience (Timeout, Retry, Circuit Breaker)

| Field | Value |
|---|---|
| **Status** | FOUNDATION_ONLY |
| **Classes** | `CircuitBreakerExecutor`, `ResilienceConfiguration` |
| **Source** | `platform/resilience/` |
| **Dependency** | `spring-cloud-starter-circuitbreaker-resilience4j` |
| **Usage** | Wrap outbound calls with `CircuitBreakerExecutor.run(name, Supplier, fallback)` |
| **Config** | Standard Resilience4j properties (`resilience4j.*`) |
| **When to use** | Outbound HTTP/infrastructure calls requiring fault tolerance |
| **When NOT to use** | Do not wrap every call by default — justify per integration point |
| **Related doc** | `docs/api/outbound-http.md` |

---

## CAP-08: Structured Logging / Observability

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Classes** | `PlatformEventLogger`, `PlatformLogEvent`, `LogEventType`, `LogSanitizer`, `TraceExecution`, `ExecutionTraceAspect` |
| **Source** | `platform/logging/` |
| **Log format** | Logstash JSON (Spring Boot structured logging) |
| **Sanitizer** | `LogSanitizer.sanitize(String)` strips control characters and truncates strings; `sanitizeHeader(name, value)` redacts values for sensitive header keys such as `Authorization`, `Cookie`, and `Secret`. There is no generic text/PII regex detector. |
| **Trace annotation** | `@TraceExecution` → aspect logs method entry/exit timing |
| **Properties** | `ObservabilityProperties` — `platform.observability` |
| **Slow request** | `platform.observability.slow-request-threshold` (default: 1s) |
| **Access log** | `HttpAccessLogFilter` — logs all HTTP requests |
| **Operational limitation** | Sensitive data must still be removed at the producer; the template does not promise full secret scanning of arbitrary message text. |

---

## CAP-09: Metrics and Tracing

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Metrics** | Micrometer + Prometheus (`/actuator/prometheus`) |
| **Tracing** | Micrometer Tracing + OpenTelemetry bridge |
| **Sample rate** | `management.tracing.sampling.probability` (default: 0.1) |
| **Properties** | Spring Boot `management.*` tracing config and `ObservabilityProperties` for `platform.observability.*` |
| **Operational limitation** | The template does not define a custom `platform.tracing.*` namespace; tracing is configured via the standard Boot / Actuator properties. |

---

## CAP-10: Async Executor

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Configuration** | `AsyncConfiguration` — `platform/async/AsyncConfiguration.java` |
| **Features** | `@EnableAsync`, context-propagating executor with MDC and security context handoff |
| **Pool** | Fixed default `ThreadPoolTaskExecutor` with `corePoolSize=4`, `maxPoolSize=16`, `queueCapacity=500` |
| **Shutdown** | `waitForTasksToCompleteOnShutdown=true`, `awaitTerminationSeconds=20` |
| **Context** | Request context, MDC, and security context are propagated to async work; the task decorator clears them in `finally` |
| **Operational limitation** | No custom `platform.async.*` properties are defined; the executor sizing is fixed in code rather than externally configurable |
| **When to use** | All `@Async` work; never use `new Thread()` |
| **Related doc** | `docs/api/idempotency.md` |

---

## CAP-11: Scheduler

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Classes** | `JobRunner` |
| **Source** | `platform/scheduling/` |
| **Features** | `@Scheduled` support, structured error handling wrapper |
| **When to use** | Periodic background jobs (e.g. Outbox poller) |

---

## CAP-12: Kafka Event Publisher

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.messaging.kafka.enabled=false` by default) |
| **Class** | `KafkaEventPublisher` — `platform/messaging/KafkaEventPublisher.java` |
| **Envelope** | `EventEnvelope<T>` — `platform/messaging/EventEnvelope.java` |
| **Factory** | `EventEnvelopeFactory` — `platform/messaging/EventEnvelopeFactory.java` |
| **Error handling** | `KafkaErrorHandlingConfiguration` |
| **When to use** | Publishing integration events to Kafka topics |
| **When NOT to use** | Publishing reliable post-mutation events without Outbox |
| **Related doc** | `docs/messaging/outbox.md` |

---

## CAP-13: EventEnvelope

| Field | Value |
|---|---|
| **Status** | MANDATORY (when using Kafka) |
| **Class** | `EventEnvelope<T>` — `platform/messaging/EventEnvelope.java` |
| **Fields** | `eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, `traceId`, `correlationId`, `causationId`, `payload` |
| **Factory** | `EventEnvelopeFactory.create(eventType, eventVersion, causationId, payload)` |
| **Operational limitation** | The factory enriches metadata from the current `RequestContext` when present; it does not invent a synthetic actor or correlation state on its own. |
| **When NOT to use** | Never publish raw payload objects without wrapping in EventEnvelope |
| **Related doc** | `docs/messaging/outbox.md` |

---

## CAP-14: Transactional Outbox

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.messaging.outbox.enabled=false` by default) |
| **Classes** | `OutboxService`, `OutboxPersistenceService`, `OutboxPublisherJob`, `OutboxEventJpaEntity`, `OutboxEventRepository`, `OutboxStatus` |
| **Source** | `platform/persistence/outbox/` |
| **DB table** | `platform_outbox_event` (created, loaded, and managed only when `platform.messaging.outbox.enabled=true`) |
| **States** | `PENDING` → `PROCESSING` → `PUBLISHED` (or `FAILED` → retry → `DEAD` if exhausted) |
| **Poll interval** | `platform.messaging.outbox.poll-interval` (default: 1000ms) |
| **Max attempts** | Per-event `max_attempts` field (default: 5) |
| **Concurrency** | `FOR UPDATE SKIP LOCKED` claim selection plus claim-token/lease transition fencing; stale workers cannot change a later claim |
| **Payload** | Stored event JSON is sent to Kafka raw, without parse/reserialize |
| **Guarantee** | **At-least-once** publication (not exactly-once); a crash after broker success before fenced DB transition can duplicate delivery |
| **When to use** | Reliable event publication after DB mutation |
| **Related doc** | `docs/messaging/outbox.md` |

---

## CAP-15: Inbox / Idempotent Consumer

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.messaging.inbox.enabled=false` by default) |
| **Classes** | `InboxService`, `InboxEventJpaEntity`, `InboxEventRepository` |
| **Source** | `platform/persistence/inbox/` |
| **DB table** | `platform_inbox_event` (created, loaded, and managed only when `platform.messaging.inbox.enabled=true`) |
| **Key** | `consumer + eventId` unique pair |
| **When to use** | Deduplicating consumed Kafka events |
| **Related doc** | `docs/messaging/outbox.md` |

---

## CAP-16: REST Idempotency

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.idempotency.enabled=false` by default); when enabled, applies only to explicit `@IdempotentOperation` MVC operations |
| **Classes** | `IdempotencyFilter`, `IdempotencyStore`, `IdempotencySupport`, `IdempotencyKey`, `IdempotencyScope`, `IdempotencyRecordJpaEntity`, `IdempotencyRecordRepository`, `IdempotentOperation` |
| **Source** | `platform/idempotency/` |
| **DB table** | `platform_idempotency_record` (created, loaded, and managed only when `platform.idempotency.enabled=true`); scoped by `operation_scope`, `caller_scope`, and `idempotency_key` |
| **Header** | `Idempotency-Key`; alone it does not change an endpoint |
| **Fingerprint** | length-prefixed SHA-256 of stable operation/method/path/query/media type/relevant If-Match/If-None-Match/exact bounded raw body bytes |
| **Excluded inputs** | Content-Length, Authorization/Cookie, User-Agent, Date, request IDs, trace headers |
| **Config** | `platform.idempotency.ttl`, `max-body-bytes`, `max-response-bytes` |
| **Replay** | stored status, body, and media type; no arbitrary header replay |
| **Concurrency semantics** | The implementation uses a unique row claim plus an `INSERT ... WHERE NOT EXISTS`-style fence, but the template does not provide a verified PostgreSQL concurrency proof for expired-record reclaim. Mismatched fingerprints become `CONFLICT`, and expired rows are recycled by TTL semantics. |
| **Operational limitation** | There is no automatic long-term retention cleanup job in the template; cleanup or purge cadence is service-owned if retention is a concern. The source also notes an expiry-claim race risk that requires real Postgres validation before making strong distributed guarantees. |
| **Related doc** | `docs/api/idempotency.md` |

---

## CAP-17: Cache / Redis

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.cache.enabled=false` by default) |
| **Configuration** | `CacheConfiguration` — `platform/cache/CacheConfiguration.java` |
| **Backend** | When enabled, the default backend selection is Redis (`platform.cache.type` defaults to `redis` when not set). The template configures a `RedisCacheConfiguration` with a 5-minute TTL and `disableCachingNullValues()`. |
| **Default TTL** | 5 minutes (`Duration.ofMinutes(5)`) |
| **Null values** | Disabled (`disableCachingNullValues()`) |
| **Operational limitation** | This template does not implement an L1/L2 multi-level cache. It is a single backend layer; if a service needs a different cache strategy, it must add its own cache layer explicitly. Redis is not assumed to be running in every environment. |
| **When to use** | Read-heavy reference data; explicitly justified per service |

---

## CAP-18: Client Log Ingestion

| Field | Value |
|---|---|
| **Status** | OPTIONAL (`platform.observability.client-logging.enabled=false` by default) |
| **Controller** | `ClientLogController` — `adapter/in/web/clientlog/ClientLogController.java` |
| **Service** | `ClientLogIngestionService` — `platform/clientlog/ClientLogIngestionService.java` |
| **Rate limiter** | `ClientLogRateLimiter` (interface), `DefaultClientLogRateLimiter` |
| **Config prefix** | `platform.observability.client-logging` |
| **Key properties** | `max-batch-size` (100), `max-body-bytes` (524288), `max-message-length` (4096), `rate-limit-per-minute` (100) |
| **Endpoint** | `POST /api/v1/client-logs/batch` |
| **Auth required** | Yes (inherits security mode) |
| **Rate limiting** | The default limiter resolves by `actorId` when present; otherwise it falls back to the client IP. It is in-memory and per-process, not a distributed global limit. |
| **Body protection** | Endpoint-local pre-MVC bounded replayable-body filter checks declared and actual bytes, returns RFC 9457 413; DTO/controller also limit parsed batch size |
| **Operational limitation** | The template exposes an optional client-log intake surface; it does not claim automatic PII scrubbing for arbitrary message text. Sensitive metadata and producer-side privacy decisions remain service-owned. |

---

## CAP-19: Version / ETag

| Field | Value |
|---|---|
| **Status** | FOUNDATION_ONLY |
| **Class** | `VersionEtag` — `platform/web/VersionEtag.java` |
| **Purpose** | Reusable numeric ETag / If-Match validation utility; service endpoints own aggregate-version and response wiring |
| **Exceptions** | `InvalidEtagException`, `PreconditionFailedException`, `PreconditionRequiredException` |
| **When to use** | PUT/PATCH endpoints on versioned resources |
| **Related doc** | `docs/api/rest-conventions.md` |

---

## CAP-20: Startup Validation

| Field | Value |
|---|---|
| **Status** | MANDATORY |
| **Class** | `StartupConfigurationValidator` — `platform/configuration/StartupConfigurationValidator.java` |
| **Purpose** | Fails fast on invalid configuration at startup |
| **When to extend** | Add service-specific checks using `@PostConstruct` with `ConfigurationException` |

---

## CAP-21: S2S Authentication Foundation

| Field | Value |
|---|---|
| **Status** | FOUNDATION_ONLY |
| **Current state** | Inbound JWT resource-server is implemented. Outbound S2S auth has a clean extension point in `RestClientConfiguration` but no default token acquisition. |
| **Extension point** | Add `ClientRegistrationRepository` + `OAuth2AuthorizedClientManager` beans; apply token interceptor in `RestClientConfiguration` |
| **Related doc** | `docs/api/service-to-service-auth.md` |

---

## Flyway Migrations

| Migration Location | Purpose |
|---|---|
| `db/migration/core/V1__init_core.sql` | Baseline universal core microservice migration |
| `db/migration/optional/idempotency/V100__create_idempotency_table.sql` | Idempotency record schema (loaded when `platform.idempotency.enabled=true`) |
| `db/migration/optional/outbox/V200__create_outbox_table.sql` | Transactional outbox event schema (loaded when `platform.messaging.outbox.enabled=true`) |
| `db/migration/optional/inbox/V300__create_inbox_table.sql` | Inbox event schema (loaded when `platform.messaging.inbox.enabled=true`) |

## ArchUnit Rules (enforced)

See `CleanArchitectureTest`:
- Domain is framework-independent
- Application does not depend on outer layers
- Inbound adapters do not reach into outbound adapters
- Controllers live in `adapter.in.web`
- Use cases live in `application.usecase`
