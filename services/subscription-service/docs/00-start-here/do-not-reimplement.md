# Do Not Reimplement

**Use this file before creating any utility class, configuration, or infrastructure code.**

This is the anti-duplication index. Look up what you need here first.

---

## Format

```
NEED → EXISTING CAPABILITY → SOURCE LOCATION → DO NOT CREATE → WHY
```

---

## ID Generation

**NEED**: Generate a unique ID for a new entity, event, or record

**USE**: `IdGenerator.nextId()` → `RandomUuidGenerator` (Spring bean)

**SOURCE**: `platform/id/IdGenerator.java`, `platform/id/RandomUuidGenerator.java`

**DO NOT CREATE**: `UUID.randomUUID()` inline, `IdService`, `EntityIdGenerator`, another UUID generator class

**WHY**: The interface allows deterministic substitution in tests (`FixedIdGenerator` in test sources)

---

## Current Time / Timestamp

**NEED**: Get current time for an entity, event, or log entry

**USE**: `Clock` bean from `TimeConfiguration` → `clock.instant()`

**SOURCE**: `platform/configuration/TimeConfiguration.java`

**DO NOT CREATE**: `Instant.now()` inline, `TimestampService`, `DateUtil`, another clock bean

**WHY**: `Clock` is injectable and replaceable in tests. UTC consistency is enforced.

---

## Request / Correlation Context

**NEED**: Access the current request ID, correlation ID, or actor ID

**USE**: `RequestContextHolder.current()` → `Optional<RequestContext>`

**SOURCE**: `platform/context/RequestContext.java`, `platform/context/RequestContextHolder.java`

**DO NOT CREATE**: Another ThreadLocal-based context, `MDCUtil`, `CorrelationHolder`, `RequestScopedBean` for this purpose

**WHY**: Context is populated by `RequestContextFilter` and propagated to async threads and outbound HTTP automatically

---

## Authenticated Actor

**NEED**: Get the currently authenticated user's ID or roles

**USE**: `CurrentActorProvider.current()` → `CurrentActor` (id, roles, authenticated)

**SOURCE**: `platform/security/CurrentActorProvider.java`, `platform/security/SpringSecurityCurrentActorProvider.java`

**DO NOT CREATE**: `SecurityContextHolder.getContext()` inline in business code, another actor/principal resolver

**WHY**: Decouples domain/application from Spring Security API

---

## API Error Responses

**NEED**: Return a structured error to the API caller

**USE**: `ApiProblemFactory.create(HttpStatus, type, title, detail, code, request)` → returns `ProblemDetail`

**SOURCE**: `platform/web/error/ApiProblemFactory.java`

**DO NOT CREATE**: Custom error DTO, error envelope class, another factory, `ErrorResponse` record

**WHY**: `ProblemDetail` is RFC 9457 standard; all API errors are handled by `GlobalExceptionHandler` consistently

---

## Security Headers

**NEED**: Add security headers to HTTP responses (CSP, X-Frame-Options, etc.)

**USE**: `ApiSecurityHeadersFilter` — already registered and active

**SOURCE**: `platform/web/ApiSecurityHeadersFilter.java`

**DO NOT CREATE**: Another filter or interceptor for security headers

---

## Outbound HTTP Calls

**NEED**: Make an HTTP call to another service or API

**USE**: `RestClient` bean (`platformRestClient`) from `RestClientConfiguration`

**SOURCE**: `platform/httpclient/RestClientConfiguration.java`

**DO NOT CREATE**: Another `RestTemplate`, another `RestClient`, raw `HttpClient` usage, `WebClient` (unless async non-blocking is required)

**WHY**: The platform `RestClient` automatically propagates `X-Request-Id` and `X-Correlation-Id`, maps errors to `RemoteServiceException`

---

## Propagate Request / Correlation IDs on Outbound Calls

**NEED**: Forward correlation headers when calling another service

**USE**: Automatic — the `platformRestClient` interceptor handles this

**SOURCE**: `RestClientConfiguration` requestInterceptor

**DO NOT CREATE**: Manual header copying in service code or adapters

---

## Timeout on Outbound Call

**NEED**: Apply a connect or read timeout to an outbound HTTP call

**USE**: `HttpClientProperties` configuration — `platform.http-client.connect-timeout`, `platform.http-client.read-timeout`

**SOURCE**: `platform/configuration/HttpClientProperties.java`, `RestClientConfiguration.java`

**DO NOT CREATE**: Per-call timeout logic; configure at property level

---

## Retry / Circuit Breaker

**NEED**: Apply retry or circuit breaker behavior to an outbound call

**USE**: `CircuitBreakerExecutor.run(name, Supplier, fallback)`

**SOURCE**: `platform/resilience/CircuitBreakerExecutor.java`, `ResilienceConfiguration.java`

**DO NOT CREATE**: Manual retry loops, another Resilience4j configuration bean

---

## Kafka Event Publishing

**NEED**: Publish an event to a Kafka topic

**USE**: `KafkaEventPublisher.publish(topic, key, EventEnvelope)` OR save to Outbox if at-least-once reliability is required

**SOURCE**: `platform/messaging/KafkaEventPublisher.java`

**DO NOT CREATE**: Direct `KafkaTemplate` usage in application or domain code

---

## Event Envelope

**NEED**: Wrap a payload for Kafka publication

**USE**: `EventEnvelopeFactory.create(eventType, eventVersion, causationId, payload)` → `EventEnvelope<T>`

**SOURCE**: `platform/messaging/EventEnvelopeFactory.java`, `platform/messaging/EventEnvelope.java`

**DO NOT CREATE**: Raw payload publishing, custom envelope DTO

---

## Reliable Post-Mutation Event Publication

**NEED**: Publish an event reliably after a database mutation (at-least-once semantics)

**USE**: `OutboxService.enqueue(topic, key, EventEnvelope<?>)` — enqueue in the same DB transaction, then let `OutboxPublisherJob` deliver it

**SOURCE**: `platform/persistence/outbox/OutboxService.java`

**DO NOT CREATE**: Ad-hoc `save(); kafkaPublish()` pattern without Outbox — this risks data loss if process crashes between the two calls

---

## Deduplicate Consumed Events

**NEED**: Deduplicate a consumed Kafka event (logical idempotency)

**USE**: `InboxService.executeOnce(consumer, eventId, Runnable)` — records the consumer/event pair in
`platform_inbox_event` before running the action; duplicate or concurrent uniqueness conflicts return
`false` and skip the action

**SOURCE**: `platform/persistence/inbox/InboxService.java`, `platform/persistence/inbox/InboxEventRepository.java`,
`db/migration/optional/inbox/V300__create_inbox_table.sql`

**DO NOT CREATE**: Custom deduplication table or logic. Enable the optional capability with
`platform.messaging.inbox.enabled=true` before using its bean or table.

---

## Logical / Single-Store CQRS (Architecture Convention)

**NEED**: Deliberately separate command/write responsibilities from query/read responsibilities in a service.

**USE**: The existing `application.port.in`, `application.usecase`, `application.port.out`, and adapter structure. Use read DTOs/projections and read-specific persistence methods only where the service needs them; command paths preserve domain invariants and use write-oriented ports.

**SOURCE**: The template has no CQRS runtime capability; see `docs/architecture/cqrs.md`, `application/` package documentation, and `CleanArchitectureTest`.

**DO NOT CREATE**: `CommandBus`, `QueryBus`, handler registry, marker framework, `ReadDatabase`, `WriteDatabase`, read/write data source, second PostgreSQL instance, Kafka synchronization, CDC, event store, or projection worker merely because CQRS is requested.

**WHY**: Template V1 permits selective logical command/query separation while using the same service-owned PostgreSQL database. GET/POST alone is not CQRS, and physical storage separation requires a separate architecture decision.

---

## REST Idempotency

**NEED**: Ensure a POST/PUT/PATCH API call is idempotent (same result on retry)

**USE**: Annotate a replay-safe MVC operation with `@IdempotentOperation("stable-operation-scope")`; clients then send `Idempotency-Key`

**SOURCE**: `platform/idempotency/IdempotencyFilter.java`, `platform/idempotency/IdempotencyStore.java`, `platform/idempotency/IdempotentOperation.java`, `platform/idempotency/IdempotencyScope.java`

**DO NOT CREATE**: A second idempotency mechanism, global keyed-mutation behavior, another idempotency table, or use idempotency/outbox/inbox tables, beans, or JPA entities unless explicitly enabled in service configuration (`platform.idempotency.enabled=true`, `platform.messaging.outbox.enabled=true`, `platform.messaging.inbox.enabled=true`). Core migrations (`db/migration/core`) run by default; optional capability migrations (`db/migration/optional/*`), beans, and JPA entities are loaded and created only when enabled.

---

## Client Log Ingestion

**NEED**: Accept bounded browser/client diagnostic logs

**USE**: `POST /api/v1/client-logs/batch` with `ClientLogController`; enable only with `platform.observability.client-logging.enabled=true`

**SOURCE**: `adapter/in/web/clientlog/ClientLogController.java`, `platform/clientlog/ClientLogIngestionService.java`, `platform/clientlog/DefaultClientLogRateLimiter.java`

**DO NOT CREATE**: Another client-log endpoint, rate limiter, or raw metadata logger. Reuse the sanitizer and actor/remote-address/anonymous rate-limit fallback; never trust raw `X-Forwarded-For`.

---

## Async Execution

**NEED**: Execute a task asynchronously

**USE**: `@Async` on a `@Service` method — the platform `AsyncConfiguration` provides a context-propagating executor

**SOURCE**: `platform/async/AsyncConfiguration.java`

**DO NOT CREATE**: `new Thread(...)`, `CompletableFuture.runAsync()` with default pool, another executor bean

---

## Scheduled Jobs

**NEED**: Run a periodic background task

**USE**: `@Scheduled` on a `@Component` method — scheduling is enabled by `AsyncConfiguration`

**SOURCE**: `platform/async/AsyncConfiguration.java`, `platform/scheduling/JobRunner.java`

**DO NOT CREATE**: Manual scheduling, Quartz (unless complex dependency required)

---

## Caching

**NEED**: Cache expensive or frequently-read data

**USE**: Spring `@Cacheable` / `@CacheEvict` — `CacheConfiguration` enables the selected cache provider when `platform.cache.enabled=true`

**SOURCE**: `platform/cache/CacheConfiguration.java`

**DO NOT CREATE**: Manual ConcurrentHashMap caching, another cache manager bean

---

## Optimistic Concurrency / ETags

**NEED**: Prevent lost-update problems on mutable REST resources

**USE**: `VersionEtag.fromVersion(version)` and `VersionEtag.requireMatch(ifMatch, currentVersion)` in a service-owned versioned-resource endpoint

**SOURCE**: `platform/web/VersionEtag.java`, `platform/web/error/PreconditionFailedException.java`, `platform/web/error/PreconditionRequiredException.java`

**DO NOT CREATE**: A second ETag parser or generic controller-level version policy; aggregate version and response wiring are service-specific

---

## Log Sanitization

**NEED**: Redact sensitive data before logging

**USE**: `LogSanitizer.sanitize(String input)`

**SOURCE**: `platform/logging/LogSanitizer.java`

**DO NOT CREATE**: Inline regex redaction, custom sanitizer class

---

## Structured Technical Events

**NEED**: Emit a structured audit/technical log event

**USE**: `PlatformEventLogger.log(PlatformLogEvent)` with a `LogEventType`

**SOURCE**: `platform/logging/PlatformEventLogger.java`, `platform/logging/LogEventType.java`

**DO NOT CREATE**: Unstructured log statements for domain-critical technical events

---

## CORS Configuration

**NEED**: Enable CORS for browser clients

**USE**: `platform.security.cors-enabled=true` + `platform.security.cors-allowed-origins=...`

**SOURCE**: `SecurityConfiguration.corsConfigurationSource()`

**DO NOT CREATE**: Another `CorsConfigurationSource` bean or manual CORS filter

---

## Startup Configuration Validation

**NEED**: Fail fast on misconfigured properties

**USE**: Add `@PostConstruct` checks throwing `ConfigurationException` in a `@Component`

**SOURCE**: `platform/configuration/StartupConfigurationValidator.java`, `platform/web/error/ConfigurationException.java`

**DO NOT CREATE**: Exception in `main()` method, system exit calls, another validator component
