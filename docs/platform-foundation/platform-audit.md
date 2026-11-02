# TutorNET Backend Platform Audit

**Audit date:** 2026-11-03

**Scope:** `spring-backend-microservice-template`, principally `com.company.microservice.platform`; read-only quality/readiness assessment. No production code, migrations, tests, shared contracts, or service implementations were changed during this audit.

**Audited revision:** repository `HEAD` `ce80d975bd7cc84dd6fa68cd40854ccf5f017799`. The working tree was already dirty: it includes prior Spring Boot audit edits in the template and unrelated workspace changes. Findings describe the current working tree, not a clean checkout of that commit.

## 1. Executive assessment

### Overall gate: PLATFORM NOT READY

**Scope of verdict:** the template as the shared Spring Boot 4 application baseline, particularly its default runtime configuration, HTTP client, database migration setup, client-log ingestion, and optional idempotency.

This is not a conclusion that every platform primitive is unusable. Focused source and unit tests support several bounded capabilities. However:

1. The checked-in `spring.jackson.serialization.write-dates-as-timestamps` property fails binding in Boot 4.1.1's Jackson 3 auto-configuration. A context loading the actual YAML cannot initialize Jackson.
2. Even after correcting that key, the Boot Jackson auto-configuration provides a Jackson 3 `JsonMapper`, while the platform's mandatory `RestClientConfiguration` and security error writer require Jackson 2 `com.fasterxml.jackson.databind.ObjectMapper`. A focused production-shaped context fails without a test-only/manual mapper.
3. The platform Flyway customizer replaces all migration locations with only core and optional platform paths. It drops a service's own configured/context migration location, contrary to the workspace service-migration convention.

Additional verified behavior includes a null-metadata failure in asynchronous client-log processing and an expired-record cleanup method with no production caller. Static review also identifies a possible REST idempotency expiry race; it was not reproduced against PostgreSQL. The build is green but is not a production-startup or database correctness gate: six Docker-backed migration tests were skipped, and existing tests manually provide the Jackson 2 mapper that production configuration does not.

**Adoption consequence:** keep the platform as a provisional source of reusable ideas, not an approved baseline to copy into additional services as-is. Do not enable client logging, idempotency, or new Flyway capability combinations by assumption. Do not start broad service integration. Remediate the two Boot 4 startup blockers and Flyway location handling first, then verify the affected database and async paths.

## 2. Component review matrix

| Component | Responsibility / implementation quality | Contract and test evidence | Documentation | Readiness |
|---|---|---|---|---|
| Configuration, IDs, `Clock`, request context | Cohesive technical foundations; injectable UTC clock and bounded request IDs. Request-context cleanup occurs in `finally`. | Focused tests exist; no complete app-context verification. | Mostly accurate; capability map omits trace/span/locale from the context shape. | **READY WITH CONDITIONS** after startup blockers are resolved. |
| REST errors and validation | Central RFC 9457 `ProblemDetail` factory/handler; HTTP response details are intentionally safe. | Factory, handler, and security writer tests pass; security writer uses the missing Jackson 2 mapper. | Error contract is generally accurate. | **READY WITH CONDITIONS**; mapper serialization must be fixed. |
| Inbound security | Stateless `DENY_ALL` default; issuer-discovery JWT decoder; service-owned authorization remains possible. | MockMvc test covers unauthenticated 401; no real issuer/JWT claim integration test. | Outbound machine authentication is correctly marked foundation-only. | **READY WITH CONDITIONS**; require per-service audience/authority decisions and tests. |
| Outbound HTTP / resilience | Shared timeout-configured `RestClient`, context headers, remote problem mapping; no blanket retries. Resilience is explicit. | RestClient test manually injects a Jackson 2 mapper and therefore misses production bean wiring. | Usage guidance is sound, but runtime wiring is not. | **REQUIRES FIX** for Jackson 2 dependency. |
| Logging / tracing | Structured key-value events, bounded text/metadata and key-based redaction. No general secret/PII detector. | Sanitizer/aspect tests exist; not every log call site is a redaction boundary. | Sanitizer promise overstates implementation; trace sampling property is stale. | **READY WITH CONDITIONS**; correct documentation and keep sensitive data out at source. |
| Async / scheduling | Bounded executor propagates MDC, request context, and security context; scheduler helper logs/rethrows runtime failures. Pool sizes are hard-coded. | Async propagation tests exist. No explicit saturation/rejection test was identified. | “Configurable via Spring properties” is inaccurate. | **READY WITH CONDITIONS**; size the fixed executor per service. |
| Cache / Redis | Property-gated cache configuration; selectable Redis/Caffeine/none path is tested. It is not a Caffeine+Redis two-level cache. | Context-runner tests cover provider selection, TTL, and null caching; no live Redis test. | L1/L2 wording is inaccurate. | **READY WITH CONDITIONS** with one chosen backend and external-infrastructure verification. |
| Kafka / event envelope | Optional publisher, envelope factory and listener error handler. Envelope payload semantics remain service-owned. | Unit tests cover serialization/publication behavior; no live Kafka/broker contract test. | Event envelope field list/factory signature is stale. | **INSUFFICIENT EVIDENCE** for production delivery; at-least-once outbox may be adopted only with stated conditions. |
| Outbox | Transactional DB record, `SKIP LOCKED` claims, lease/token fencing, retries, terminal `DEAD`, raw JSON publishing. | Service-state tests use mocked repositories; Docker-backed migration tests did not run. No global or per-key ordering guarantee. | At-least-once claim is correct; ordering and database evidence need explicit limits. | **READY WITH CONDITIONS**: same local DB transaction, Postgres migration verified, consumer deduplication where needed. |
| Inbox | Unique consumer/event marker and `@Transactional` marker/action method. | Tests mock persistence; no database rollback, concurrent duplicate, or Kafka-ack integration test. | No dedicated Inbox guide found; ack and side-effect boundaries are not specified. | **INSUFFICIENT EVIDENCE** for end-to-end at-least-once processing. |
| REST idempotency | Bounded raw request fingerprint, trusted actor scope, explicit annotation, bounded response capture and replay. | Unit/store tests cover many branches but use mocked storage; no DB concurrency test for expired-record reclaim. | Overflow behavior is described accurately; “enabled when platform runs” is false. Purging and async-response constraints are not fully documented. | **REQUIRES FIX** before general reuse: expiry race and uncalled retention cleanup. |
| Client log ingestion | Endpoint-local byte cap, DTO limits, async logging, metadata key redaction and per-process rate limiter. | Controller/filter tests exist; no rate-limiter test or null-metadata ingestion test. Direct probe confirmed `Map.copyOf` throws for a legal null metadata value. | Enabled by default despite “all optional capabilities disabled”; rate-limit semantics and sanitizer claim need correction. | **REQUIRES FIX** for null metadata; default activation should be resolved before service instantiation. |
| Flyway / JPA capability isolation | Optional platform migrations and entities are conditionally selected; JPA entities are removed when features are disabled. | Focused activation test checks beans/entity names; migration execution was skipped without Docker. Flyway customizer discards service migration locations. | Conflicts with service-owned `<context>` migration layout. | **REQUIRES FIX** before adopting the template for new business services. |
| ETag / OpenAPI / other foundations | Numeric ETag utility and OpenAPI metadata are small service-wiring primitives. | Focused ETag test and compile evidence; no service contract verification. | Correctly presented as foundation-only except for stale references noted below. | **READY WITH CONDITIONS**; resource/version and published API contracts remain service-owned. |

## 3. Verified findings

### F-01 — HIGH — Boot 4 Jackson property prevents context initialization

- **Component/file:** Boot 4 configuration, [`application.yml`](../../spring-backend-microservice-template/src/main/resources/application.yml), `spring.jackson.serialization.write-dates-as-timestamps`.
- **Expected:** the date serialization setting binds and a Boot Jackson context starts.
- **Observed:** Boot 4.1.1 binds `spring.jackson.serialization` as a map keyed by Jackson 3 `SerializationFeature`. The configured kebab-case name is not a valid enum value; binding fails with `No enum constant tools.jackson.databind.SerializationFeature.write-dates-as-timestamps`.
- **Evidence:** a `ConfigDataApplicationContextInitializer` loaded the actual application YAML together with `JacksonAutoConfiguration`; context startup failed. An isolated context with `spring.jackson.datatype.datetime.write-dates-as-timestamps=false` started and serialized an `Instant` as an ISO string; setting it `true` produced a numeric timestamp.
- **Impact:** all ordinary Boot application starts using this YAML fail during Jackson configuration, before platform readiness can be established. This is a release blocker, not just a formatting discrepancy.
- **Verification:** reproduced in a no-repository-edit JShell/ApplicationContextRunner probe; full Maven tests do not load this production config.
- **Recommended correction:** remove the invalid key and use the Boot 4 datetime property after confirming the intended API date format. Add a regression test that loads the real config and asserts the exact `Instant` JSON representation.
- **Dependencies/consumers:** every service copied from this template; changing date output is a shared serialization contract and should be checked against service OpenAPI/event contracts.

### F-02 — HIGH — Mandatory platform beans require a Jackson 2 mapper Boot does not provide

- **Component/files:** [`RestClientConfiguration.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/httpclient/RestClientConfiguration.java), [`RestSecurityErrorWriter.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/security/RestSecurityErrorWriter.java), plus optional client-log/idempotency/outbox classes.
- **Expected:** the standard Boot 4 mapper is injectable into platform components.
- **Observed:** Boot 4's Jackson auto-configuration creates `tools.jackson.databind.json.JsonMapper`; it creates no `com.fasterxml.jackson.databind.ObjectMapper`. The POM resolves Jackson 3.1.5 from the Boot web starter and Jackson 2.21.5 transitively from Spring Cloud CircuitBreaker, but classpath coexistence does not create a Jackson 2 Spring bean. A focused context with Boot Jackson + RestClient auto-config and `RestClientConfiguration` failed with `NoSuchBeanDefinitionException` for Jackson 2 `ObjectMapper`.
- **Test gap:** [`RestClientConfigurationTest.java`](../../spring-backend-microservice-template/src/test/java/com/company/microservice/platform/httpclient/RestClientConfigurationTest.java) explicitly adds an `ObjectMapper` bean. [`SecurityHeaderAndAuthTest.java`](../../spring-backend-microservice-template/src/test/java/com/company/microservice/platform/security/SecurityHeaderAndAuthTest.java) also declares one manually. Those tests prove behavior after supplying a mapper, not production wiring.
- **Impact:** even after F-01 is corrected, normal service startup is expected to fail at mandatory beans unless each service adds an undocumented Jackson 2 bean. Optional capabilities using `ObjectMapper` also cannot start without it.
- **Verification:** reproduced in an isolated context with both Boot Jackson and Boot RestClient auto-configuration; no manual mapper was registered.
- **Recommended correction:** choose one supported mapper contract for the platform (Boot 4 Jackson 3 APIs or an explicitly configured/qualified Jackson 2 compatibility mapper), update all serialization boundaries coherently, and test the actual application configuration without test-provided mapper beans.
- **Dependencies/consumers:** security errors, outbound HTTP, client logging, idempotency, Kafka/outbox. This is a shared internal serialization contract with potential wire-format impact.

### F-03 — HIGH — Flyway customization drops service-owned migration locations

- **Component/file:** [`FlywayCapabilityConfiguration.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/configuration/FlywayCapabilityConfiguration.java), `flywayCapabilityCustomizer`.
- **Expected:** platform core/optional migrations coexist with each service's business migration location as required by [`services/README.md`](../../services/README.md), which places service migrations under `db/migration/<context>/`.
- **Observed:** the customizer creates a new list containing only `db/migration/core` and enabled platform optional locations, then calls `configuration.locations(...)`. It does not preserve `spring.flyway.locations` or add any business `<context>` path. A direct `FluentConfiguration` probe preloaded with `classpath:db/migration/business` ended with only `[classpath:db/migration/core]`.
- **Impact:** service business migrations outside `core` are not discovered; a new service may start against an uninitialized schema or fail Hibernate validation. This couples business migration placement to the platform's internal directory list.
- **Verification:** location override reproduced without a database. Actual Flyway execution was not run because Docker/PostgreSQL was unavailable.
- **Recommended correction:** define a composable convention for platform and service migration locations (and document the supported way to append service paths). Add a context test for effective locations and a Postgres migration test covering core + business + selected optional migrations.
- **Dependencies/consumers:** every instantiated/future service with service-owned migrations. No business migration or schema redesign is recommended by this audit.

### F-04 — MEDIUM — Legal null client-log metadata drops asynchronous ingestion

- **Component/files:** [`ClientLogEntryRequest.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/ClientLogEntryRequest.java), [`LogSanitizer.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/LogSanitizer.java), [`ClientLogIngestionService.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/ClientLogIngestionService.java).
- **Expected:** accepted metadata maps with nullable JSON values are ingested or explicitly rejected synchronously.
- **Observed:** `metadata` permits arbitrary object values; `sanitizeMetadata` preserves null; ingestion then invokes `Map.copyOf`, which throws `NullPointerException`. The service is `@Async void`, while the controller has already returned `202 Accepted`.
- **Impact:** a batch containing `{"metadata":{"field":null}}` can be accepted but lost in background processing; the exception also aborts later entries in that batch.
- **Verification:** direct probe confirmed sanitizer output `{nullable=null}` and `Map.copyOf` failure. Existing tests do not cover null metadata.
- **Recommended correction:** explicitly define whether null metadata values are preserved or dropped, implement a null-safe immutable map accordingly, and add an ingestion regression test proving the accepted event reaches the logger.
- **Dependencies/consumers:** client-log endpoint callers; no backend service or contract changes are needed unless the metadata schema is intentionally tightened.

### F-05 — MEDIUM — Source-level race risk in concurrent idempotency expiry reclaim

- **Component/file:** [`IdempotencyStore.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/idempotency/IdempotencyStore.java), `claim` / `evaluateExisting`.
- **Expected:** one request reclaims an expired key; concurrent duplicates receive `IN_PROGRESS` or replay rather than both executing.
- **Static analysis:** existing rows are read without a row lock or conditional compare-and-set. Each request that sees an expired row mutates it to `IN_PROGRESS` and returns `ACQUIRED`. Two transactions could observe expiry and both be admitted; `completeIfInProgress` is fenced only by scope and fingerprint, not by a unique claim generation. This is a source-level concurrency risk, not a reproduced PostgreSQL failure.
- **Impact:** the idempotency guarantee can fail at the TTL boundary, allowing duplicate side effects for a replay-safe operation.
- **Verification:** race identified by source review; concurrent PostgreSQL reproduction was **NOT RUN** because Docker was unavailable. Existing unit/store tests use mocks and do not test database isolation.
- **Recommended correction:** make expired-row acquisition atomic/serialized and fence completion to the acquired generation. Add a multi-transaction Postgres concurrency test before claiming the race fixed. Do not change the state machine without service/product agreement.
- **Dependencies/consumers:** services annotating mutation endpoints with `@IdempotentOperation`; this is a shared behavior contract.

### F-06 — MEDIUM — Expired idempotency records have no platform cleanup caller

- **Component/files:** [`IdempotencyStore.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/idempotency/IdempotencyStore.java), `purgeExpired`; [`IdempotencyRecordRepository.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/idempotency/IdempotencyRecordRepository.java).
- **Expected:** bounded cleanup eventually deletes expired idempotency records.
- **Observed:** `purgeExpired` is a callable method but is not scheduled or invoked by platform code; repository search found only its unit test as a caller. Expiration is checked on reuse, but expired one-off keys otherwise remain stored.
- **Impact:** for services with idempotency enabled, unique keys can cause the table to grow without bound. The index improves lookup but does not reclaim storage.
- **Verification:** source/call-site search; no database sizing test.
- **Recommended correction:** either add an explicitly configurable bounded cleanup job with observable outcomes or document that each adopting service must schedule `purgeExpired`. Add a test proving cleanup runs and remains bounded.
- **Dependencies/consumers:** services enabling REST idempotency; new scheduler settings/retention policy should be agreed before a shared behavior change.

### F-07 — LOW — Sanitizer documentation promises text/PII redaction that is not implemented

- **Component/files:** [`LogSanitizer.java`](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/LogSanitizer.java); CAP-08 of [`template-capability-map.md`](../../spring-backend-microservice-template/docs/00-start-here/template-capability-map.md).
- **Expected:** consumers understand exactly which input forms are protected.
- **Observed:** `sanitizeText` strips control characters and truncates. Redaction is based on metadata/header key names; text values and client-log messages are not scanned for credentials or PII patterns.
- **Impact:** developers may send secrets or personal data to logs under a false assumption that `sanitize(String)` removes them.
- **Verification:** source inspection; no regex/text redaction behavior exists in that method.
- **Recommended correction:** correct the contract immediately. Keep sensitive content out at the producer; if automatic text redaction is later required, define scope/false-positive requirements and test it separately.
- **Dependencies/consumers:** all callers of `LogSanitizer`; documentation correction does not change runtime behavior.

### F-08 — LOW — Client logging is active by default despite optional-capability policy

- **Component/config:** `platform.observability.client-logging.enabled` in [`application.yml`](../../spring-backend-microservice-template/src/main/resources/application.yml); service-instantiation claim in [`create-service.ps1`](../../scripts/create-service.ps1).
- **Expected:** optional capabilities are disabled unless selected during service adoption.
- **Observed:** the template default resolves to `true`; the service creation script copies the template without overriding it while describing all optional capabilities as disabled. When a service selects JWT mode, the client-log endpoint/filter/rate limiter are present unless explicitly disabled.
- **Impact:** extra HTTP surface, async work, and client-controlled log data are activated unintentionally for generated services. Default `DENY_ALL` limits immediate exposure but does not make the feature opt-in after security is configured.
- **Verification:** source/config inspection and no `CLIENT_LOGGING_ENABLED` override in the script.
- **Recommended correction:** decide whether client logging is core or optional. If optional, default it false and update local/test profiles and docs deliberately; otherwise remove it from the “all optional capabilities disabled” promise and specify its privacy/retention policy.
- **Dependencies/consumers:** future service instantiation and any service using JWT mode.

## 4. Documentation discrepancy report

| Classification | Documentation | Discrepancy |
|---|---|---|
| **INCORRECT** | [`application.yml`](../../spring-backend-microservice-template/src/main/resources/application.yml) | Jackson 2-era date serialization property is invalid for Boot 4 Jackson 3 and fails startup; see F-01. |
| **INCORRECT** | [`docs/api/idempotency.md`](../../spring-backend-microservice-template/docs/api/idempotency.md) | Says idempotency “is enabled when the platform is running”; actual property default is false and all core beans/filter are conditional. It is enabled only when configured. |
| **INCORRECT** | Capability map CAP-08 | Claims text/header sanitizer redacts credentials and PII patterns; only sensitive key names are redacted. |
| **INCORRECT** | Capability map CAP-09 | Says sampling property is `platform.tracing.sampling.probability`; actual YAML path is `management.tracing.sampling.probability`. It also attributes that setting to `ObservabilityProperties`, which does not hold it. |
| **INCORRECT** | Capability map CAP-10 | Says pool sizes are Spring-configurable; implementation hard-codes core 4, max 16, queue 500. The linked idempotency guide is not the executor's configuration reference. |
| **INCORRECT** | Capability map CAP-13 | Event fields omit `producer`, `traceId`, `correlationId`, and `causationId`, and include nonexistent `actorId`; factory signature omits required `causationId`. |
| **INCORRECT** | Capability map CAP-17 | Describes Caffeine L1 + Redis L2. Source/tests choose a cache manager/backend (`caffeine`, `redis`, or none); no two-level manager is implemented. |
| **PARTIALLY VERIFIED** | Capability map CAP-03 | Lists request/correlation/actor, but `RequestContext` also contains trace ID, span ID, and locale; HTTP filter starts with actor ID null. |
| **PARTIALLY VERIFIED** | Capability map CAP-18 / default configuration | Rate limiter is per actor when actor ID exists, otherwise per IP—not a combined IP+actor key. It is in-memory/per-process, uses a default 100/minute value, and that property is not listed in the configuration table. Client logging defaults enabled despite the general optional legend. |
| **INCOMPLETE** | Inbox guidance | No dedicated `docs/messaging/inbox.md` exists. The outbox guide mentions `executeOnce` but does not define DB rollback, consumer acknowledgement, concurrent duplicate behavior, or external side-effect constraints. |
| **INCOMPLETE** | Outbox adoption contract | At-least-once delivery is correctly documented, but ordering (including per-key ordering across workers) is not promised or explicitly disclaimed. |
| **LOW / INCORRECT COMMENT** | `OutboxStatus.java` | `PROCESSING` JavaDoc says the lease lasts until `next_attempt_at`; actual claim expiry is `lease_until`. |

The prior platform-foundation inventory is a discovery summary, not a substitute for these canonical docs. Its idempotency discrepancy note has been corrected to point to the dedicated guide.

## 5. Compatibility, security, and database assessment

### Boot/Jackson/dependencies

- Declared: Spring Boot **4.1.1**, Java release **21**, Spring Cloud BOM **2025.1.3**, springdoc **3.0.3**, Testcontainers BOM **2.0.5**.
- Resolved in the current Maven tree: Spring Framework **7.0.9**, Spring Security **7.1.1**, Spring Cloud CircuitBreaker Resilience4j **5.0.3**, Jackson 3 databind **3.1.5**, Jackson 2 databind **2.21.5**, Flyway **12.4.0**.
- Jackson 2 and 3 coexist in dependency resolution, but coexistence is not a working bridge: platform production code injects Jackson 2 while Boot auto-configures Jackson 3. This is a confirmed bean-wiring defect (F-02), in addition to the invalid property (F-01).
- Maven compilation and test execution passed; that does not prove app startup or Spring Cloud/Springdoc runtime compatibility. No official compatibility-matrix check or running service test was performed during this audit.
- Java actually executing the build was Temurin **25.0.3**; Maven Wrapper resolved Maven **3.9.9** (wrapper distribution metadata 3.9.9, wrapper 3.3.4). Compiler target is Java 21. Java 21 runtime execution was not available/verified in this run.

### Security/trust boundaries

- `DENY_ALL` is the default and `PERMIT_ALL` has profile restrictions. JWT mode discovers keys from the configured issuer and delegates signature/standard time validation to Spring Security's decoder. The generic platform provides authentication and standard authorities; it does not implement object ownership or domain authorization.
- No default OAuth2 client-credentials outbound flow, service identity, mTLS application feature, or audience property is implemented. The service-to-service guide correctly marks outbound credentials foundation-only.
- Inbound JWT audience validation is not configured in `SecurityConfiguration`. Whether tokens are audience-scoped and must be restricted to each service is an Identity/service contract decision; do not silently infer or claim it is validated.
- Access logs record method, URI path, status, timing, and request context, not request bodies or authorization headers. Client-log messages are caller-controlled text and are not secret/PII-redacted; follow F-07/F-08.
- Error responses use safe generic details for unexpected errors; internal exceptions are logged server-side. No credential example was used as evidence of a source secret.

### Database and migrations

- Core Flyway runs at the configured core location; optional idempotency/outbox/inbox locations and JPA entities are conditionally selected. Focused tests cover bean/entity activation; this is **partially verified**, not a database migration pass.
- The customizer's fixed location list breaks service-owned migration discovery (F-03).
- Migration SQL and outbox claim SQL assume PostgreSQL. No destructive operation was run.
- Database migration execution, actual Hibernate schema validation, Postgres claim-lock concurrency, inbox rollback, and optional migration combinations are **NOT RUN** because the Docker Desktop Linux engine was unavailable.
- Migration versions are V100/V200/V300. Incrementally enabling a lower-numbered optional migration after a higher version has already been applied may be ignored under Flyway's default out-of-order policy. This sequence was not exercised; add a database test before relying on progressive optional-capability activation.

## 6. Verification ledger and test quality

| Command/probe | Result | Interpretation |
|---|---|---|
| `.\mvnw.cmd -B -ntp clean verify` from `spring-backend-microservice-template` | **BUILD SUCCESS**; 135 unit tests, 0 failures/errors; JaCoCo/format/build gates passed. | Current dirty working tree compiles and its runnable tests pass. Executed on JDK 25, target release 21. |
| Failsafe `DatabaseMigrationIT` in the same gate | 6 tests, all **SKIPPED**. | Docker daemon unavailable at `npipe:////./pipe/dockerDesktopLinuxEngine`; report as **NOT RUN**, not passed. |
| Maven dependency tree: Jackson | Boot starter brings Jackson 3.1.5; Cloud CircuitBreaker transitively brings Jackson 2.21.5. | Confirms two artifacts, not two Spring mapper beans. |
| Maven dependency tree: Spring / OpenAPI | Spring 7.0.9, Security 7.1.1, CircuitBreaker 5.0.3, springdoc 3.0.3. | Versions resolve and compile; no full runtime compatibility assertion. |
| Boot Jackson `ApplicationContextRunner` with actual classpath `application.yml` | **FAIL** binding `spring.jackson.serialization` to Jackson 3 feature map. | Reproduces F-01 without editing repository files. |
| Boot Jackson date property probe | `spring.jackson.datatype.datetime.write-dates-as-timestamps=false` starts and serializes ISO; `true` serializes numeric seconds. | Verifies the Boot 4 property and observable output. |
| Boot Jackson + RestClient context without manual Jackson 2 mapper | **FAIL**: no `com.fasterxml.jackson.databind.ObjectMapper` bean. | Reproduces F-02. Existing RestClient/security tests supply a mapper manually. |
| Flyway `FluentConfiguration` probe with a service business location | Effective locations become only `[classpath:db/migration/core]`. | Reproduces F-03 without connecting to a database. |
| Sanitizer + null metadata probe | Sanitizer retains null; `Map.copyOf` throws `NullPointerException`. | Reproduces F-04. |
| Docker availability | `docker info` failed: Docker Desktop Linux engine pipe missing. | Explains database integration skips and limits transaction/concurrency verification. |

**Test-effectiveness assessment:** the suite is valuable for deterministic unit behavior, architecture/format gates, conditional bean presence, and request/security errors. Important gaps are that the only security `@SpringBootTest` uses a custom test mapper and a restricted explicit configuration; the RestClient context test registers a mapper manually; persistence behavior is mocked; no production application-context test loads the real YAML; no live Kafka/Redis test was found; and no PostgreSQL concurrency/rollback test covers idempotency or inbox. Passing 135 tests therefore did not exercise F-01/F-02/F-03/F-04.

## 7. Platform adoption readiness matrix

| Capability | Potential consumers | Status | Conditions / evidence gaps |
|---|---|---|---|
| IDs, UTC clock, request context | All services | **READY WITH CONDITIONS** | Straightforward and covered by focused tests; verify complete app startup first. |
| ProblemDetail, validation | All HTTP services | **READY WITH CONDITIONS** | Correct shape tests; Jackson mapper startup must be repaired. Domain error codes remain service-owned. |
| Inbound JWT foundation | Identity-integrated APIs | **REQUIRES CONTRACT DECISION** | Issuer/keys, audience semantics, authority mapping and object-level authorization must be specified per service. Identity service is planned, not a verified production integration here. |
| Outbound RestClient | Services calling Identity/Profile/Search/etc. | **REQUIRES FIX** | Missing Jackson 2 bean is a startup blocker; outbound OAuth2 remains unimplemented/foundation-only. |
| Logging, metrics, tracing | All services | **READY WITH CONDITIONS** | Keep secrets/PII out of messages; correct sanitizer/config docs and decide retention/sampling. |
| Async/scheduler | Services with bounded background work | **READY WITH CONDITIONS** | Fixed 4/16/500 executor and per-process scheduler; tune by workload and verify saturation behavior. |
| Cache | Read-heavy services, only if measured | **READY WITH CONDITIONS** | One backend selected; requires Redis only for Redis mode; no L1/L2 claim. Cache keys/invalidation are service-owned. |
| Kafka / event envelope | Event-producing/consuming services | **INSUFFICIENT EVIDENCE** | Topic/schema, authentication, consumer ack, broker failure and contract compatibility are service-specific; no live broker run. |
| Outbox | Services that need DB-atomic event enqueue | **READY WITH CONDITIONS** | Same local transaction and PostgreSQL; at-least-once only, no global/per-key ordering guarantee; verify migrations first. |
| Inbox | Kafka consumers requiring deduplication | **INSUFFICIENT EVIDENCE** | Add Postgres concurrent duplicate/rollback and listener-ack tests; external side effects are not made atomic by this utility. |
| REST idempotency | Replay-safe HTTP mutations | **REQUIRES FIX** | Verify and address the source-identified expiry-claim race risk and retention cleanup; keep response overflow behavior as a service contract decision. |
| Client-log ingestion | Services with an approved client-telemetry/privacy need | **REQUIRES FIX** | Fix null metadata data loss; resolve default-on behavior, sensitive-data policy, in-memory per-instance limit and retention. |
| ETag / optimistic concurrency | Services with versioned mutable resources | **READY WITH CONDITIONS** | Utility only; service owns aggregate version, conditional headers and API response contract. |
| Flyway/JPA platform capabilities | All database-backed services | **REQUIRES FIX** | Preserve service migration paths; verify core/optional/business migration combinations with Postgres. |
| WebSocket, CQRS, outbound OAuth client | Service-specific if later required | **NOT GENERALLY REUSABLE / FOUNDATION ONLY** | Dependency/extension points are not an implemented generic service capability; no assumptions should enter service plans. |

Only `profile-service` is instantiated locally; [`services/README.md`](../../services/README.md) lists the other twelve as planned. Repository discovery from the earlier phase identified Profile's local Identity as a mock and its production cross-service contract as unresolved. Do not claim that Identity, Marketplace, Search, or other planned services require a particular platform feature until their actual repositories/contracts are inspected.

## 8. Prioritized remediation plan (proposal only)

No item below was implemented during this audit.

| Priority | Proposal / affected code | Required tests | Contract/compatibility risk |
|---|---|---|---|
| **P0** | Resolve F-01 and F-02 together: replace invalid Boot 4 date configuration; standardize mapper types or provide an explicit compatibility mapper across REST errors, `RestClient`, client logs, idempotency, Kafka and outbox. | Real-YAML application-context startup with no test-supplied mapper; assert `Instant` wire format; security error and upstream ProblemDetail serialization tests. | Shared serialization behavior. Review service OpenAPI/event payload compatibility before changing output. |
| **P0** | Resolve F-03: compose platform migration locations with service-owned migration locations instead of replacing them. | Context test on effective Flyway locations; Postgres migration test for core + service + enabled optional schemas and sequential capability activation. | Database migration path is a service contract; preserve migration history and ownership. |
| **P1** | Resolve F-04: make client metadata null semantics consistent between request DTO, sanitizer, and immutable event metadata. | Test null metadata, mixed batch, logger receives each entry, controller status behavior. | Avoid silently changing the JSON schema; decide preserve-vs-drop for null values. |
| **P1** | Resolve F-05/F-06: atomic expired-key claim fencing plus explicit bounded cleanup/retention ownership. | Multi-transaction Postgres expiry race, stale completion, cleanup batch and concurrent claim tests. | Changes idempotency availability/expiry behavior; agree on TTL and replay policy first. |
| **P1** | Resolve F-08: decide whether client logging is optional or core; make service-instantiation defaults and docs agree. Correct F-07 sanitizer description. | Capability activation defaults test; documentation/config consistency check. If privacy filter behavior changes, add realistic safe-secret cases. | Default endpoint activation and retention/privacy policy affect every newly instantiated service. |
| **P2** | Specify Inbox transaction and consumer-ack contract; test DB duplicate races, rollback on action failure, and redelivery. | Postgres integration with real transaction manager; Kafka listener test only if service chooses this consumer pattern. | Do not imply external side effects are atomic; this may require service-specific transaction/outbox decisions. |
| **P2** | Decide JWT audience and authority mapping with Identity/service owners; add per-service validators where contract requires them. | Signed test tokens for issuer, audience, expiry, roles/scopes; reject wrong-audience token. | Shared security policy; requires Identity contract decision. |
| **P3** | Correct capability map, idempotency guide, Inbox docs/navigation, rate-limit docs, OutboxStatus comment, and state ordering guarantees. | Doc review plus reference/config search. | Documentation-only except where it forces a shared contract choice. |

## 9. Recommended stable/provisional baseline

**Potential stable primitives after startup baseline repair:** ID generation, injected UTC clock, request context, RFC 9457 error construction, security headers, timeout-configured HTTP client design, bounded async executor, and numeric ETag utility. Treat these as technical helpers, not business policies.

**Remain provisional until verified:** Boot 4 Jackson wiring, Flyway service migration composition, client-log ingestion, idempotency persistence/concurrency/retention, Inbox end-to-end transaction/ack behavior, live Kafka delivery, and Redis runtime configuration.

**Keep service-specific:** token audiences and authorities, object authorization, event schemas/topics/order, retry/fallback semantics, cache keys/invalidation, business migrations, idempotency operation scopes, error codes, and workflows. The shared platform must not acquire TutorNET domain ownership.

## 10. Next-session handoff

- **Repository/revision:** `D:\tutor-net`, `HEAD ce80d975bd7cc84dd6fa68cd40854ccf5f017799`; review was against the current dirty tree. Prior template audit edits remain uncommitted; unrelated frontend/evidence modifications were preserved.
- **Audit artifact:** this file; platform inventory and service discovery are linked from [`README.md`](README.md). Generated audit material is outside the template, honoring the template's no-generated-report rule.
- **Confirmed blockers:** F-01 invalid Boot 4 Jackson property; F-02 missing Jackson 2 mapper bean; F-03 Flyway drops service migrations.
- **Other evidence:** F-04 client-log null metadata loss was reproduced at the sanitizer/immutable-map boundary; F-05 is a source-identified idempotency expiry-claim race risk not reproduced against PostgreSQL; F-06 expired records have no platform cleanup caller.
- **Verification:** the historical full `clean verify` passed (135 tests); six Docker migration tests skipped because Docker Desktop was unavailable. Actual app startup and Java 21 runtime remain unverified. JShell probes reproduced F-01, F-02, F-03, and F-04 as documented.
- **Unresolved decisions:** mapper strategy/date serialization wire contract; client logging default and null value policy; idempotency expiry/overflow/retention contract; JWT audience/authority policy; Inbox ack and external side-effect guarantees; optional migration version ordering.
- **Exact next action:** authorize a bounded template-only P0 remediation for Jackson 3 configuration/mapper wiring and Flyway location composition, with regression tests. Do not mass-integrate services or begin broad refactoring until that gate passes.

## Audit close

**Reproduced runtime failures:** F-01 and F-02; F-04 was reproduced at the sanitizer/immutable-map boundary and its asynchronous endpoint impact follows from the inspected call path.

**Verified configuration/source behavior:** F-03 (effective locations replaced in a configuration probe), F-06 (no production caller found for cleanup), and F-08 (enabled template default conflicts with optionality guidance).

**Static-analysis risk, not reproduced:** F-05 (concurrent expiry reclaim).

**Documentation defect:** F-07.

**Not verified:** database-backed migrations and concurrency, full service startup, Java 21 runtime, live Kafka/Redis, and service-specific security contracts. Inbox rollback and duplicate races, plus Outbox database claim/delivery behavior, remain unverified; unit/mock evidence is not end-to-end integration evidence.

**Production remediation:** not performed; the next action requires separate implementation authorization.
