# TutorNET Platform Baseline Manifest

## Baseline identity

- Repository: `FinalPBL/tutor-net`
- Working branch: `fix/spring-boot-template`
- Verified template revision: `5ed190a19942e692bad1997fa78e1fc82cc51597`
- Verified remote: `https://github.com/FinalPBL/tutor-net.git`
- Template runtime baseline: Java 21 + Spring Boot 4.1.1
- Template source of truth: [spring-backend-microservice-template/README.md](../../spring-backend-microservice-template/README.md)
- Current service source checked in: [services/profile-service/README.md](../../services/profile-service/README.md)

This document is a versioned adoption baseline. It records the platform state as committed and verified by the current branch; it does not claim full production integration coverage for every optional capability.

## Verified platform baseline

### Java and framework stack

- Java: 21, enforced by the template and by the Profile Service Maven configuration.
- Spring Boot: 4.1.1.
- Web stack: Spring MVC, Servlet stack, `RestClient`, validation, security, JPA, Flyway.
- Observability: Micrometer + Prometheus + OpenTelemetry bridge.
- Optional capacities: Redis, Caffeine, Kafka, Outbox, Inbox, client log ingestion.
- All optional features remain disabled by default unless a service explicitly enables them.

### Supported technical capabilities

These are supported by source and by the current template implementation:

- ID generation via UUID-based `IdGenerator` / `RandomUuidGenerator`
- UTC `Clock` provided by `TimeConfiguration` (`Clock.systemUTC()`)
- Request context propagation with request/correlation/trace/span metadata
- RFC 9457 `ProblemDetail` error handling
- Security baseline with `DENY_ALL` default mode and JWT resource server support
- Outbound HTTP via shared `RestClient` with request-context headers and remote-problem mapping
- Structured logging and sanitization via `LogSanitizer` and platform event logger
- Async execution with request/MDC/security context propagation
- Flyway extension that preserves existing configured migration locations and appends platform capability migrations only when enabled
- Optional Kafka event publishing with `EventEnvelope`
- Optional Outbox / Inbox capability scaffolding when enabled
- Optional cache selection with Redis backend when enabled
- ETag helper for versioned resource checks
- Startup validation for invalid configuration

### Optional capabilities and defaults

| Capability | Default | Verified semantics |
|---|---|---|
| Security mode | `DENY_ALL` | Default denies access until a service defines an explicit mode |
| Client logging | `false` | Disabled unless `platform.observability.client-logging.enabled=true` |
| Cache | `false` | Redis cache only when `platform.cache.enabled=true` and Redis mode is active |
| Idempotency | `false` | Enabled only when the service opts in explicitly |
| Kafka | `false` | Publisher is not active by default |
| Outbox | `false` | DB-backed outbox is not active unless enabled |
| Inbox | `false` | Consumer deduplication is disabled unless enabled |

### Required infrastructure

The platform is designed to support the following operating dependencies when the relevant capability is enabled:

- PostgreSQL for JPA/Flyway-backed service data.
- Redis only for services that explicitly enable the cache capability.
- Kafka only for services that explicitly enable Kafka and event publishing/consumption.
- OAuth/JWT issuer configuration for JWT-based authentication.
- Optional MinIO/S3-compatible storage for file-oriented services, as demonstrated by the Profile Service.

### Configuration conventions

- Platform configuration lives behind the `platform.*` namespace.
- Security defaults remain conservative: `platform.security.mode` defaults to `DENY_ALL`.
- `spring.jackson.time-zone` is set to `UTC`.
- Careful defaults prevent accidental activation of optional features in newly instantiated services.
- Service-owned Flyway migrations are kept under the service's own migration path; platform migrations are additive only.

## Verification evidence

The following verification was performed against the committed source and the exercised build/test gates:

- Template verification succeeded via Maven: `spring-backend-microservice-template/.\mvnw.cmd -B -ntp clean verify`.
- `TimeConfiguration` returns a UTC clock: [TimeConfiguration.java](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/configuration/TimeConfiguration.java)
- `application.yml` sets `spring.jackson.time-zone: UTC` and default security/config values: [application.yml](../../spring-backend-microservice-template/src/main/resources/application.yml)
- `FlywayCapabilityConfiguration` preserves configured locations and adds only optional platform migrations: [FlywayCapabilityConfiguration.java](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/configuration/FlywayCapabilityConfiguration.java)
- `AsyncConfiguration` wires a fixed thread pool with request/MDC/security context propagation: [AsyncConfiguration.java](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/async/AsyncConfiguration.java)
- `CacheConfiguration` is conditional and Redis-backed when enabled: [CacheConfiguration.java](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/cache/CacheConfiguration.java)
- `IdempotencyStore` implements a TTL-based reclaim and replay model, but its expiry race and cleanup ownership remain design-level limitations rather than verified production guarantees: [IdempotencyStore.java](../../spring-backend-microservice-template/src/main/java/com/company/microservice/platform/idempotency/IdempotencyStore.java)
- Client logging is disabled by default in the template and enabled only with explicit configuration: [application.yml](../../spring-backend-microservice-template/src/main/resources/application.yml)
- The Profile Service is verified locally as a service implementation, but its Docker-backed integration tests are blocked by unavailable Docker in this environment: [services/profile-service/README.md](../../services/profile-service/README.md) and the Maven fail-safe report from the service verification step.

## Known limitations and unresolved risks

The baseline is controlled and conditional, not fully production-verified.

- PostgreSQL integration verification remains incomplete because the Docker-backed service tests could not run in this environment.
- Kafka, Redis, Outbox, and Inbox behavior remain service-specific and require live broker/database verification before production claims.
- REST idempotency expiry-race conditions were identified by source review; no live PostgreSQL concurrency reproduction was executed here.
- Expired idempotency cleanup has no runtime caller in the platform, so retention must be service-owned if enabled.
- Client-log metadata null handling is source-verified as safe; privacy and retention policy remain product-level decisions.
- Distributed-system guarantees (multi-process ordering, Kafka delivery, cross-service auth) are not assumed to be proven across the entire TutorNET platform.

## Unresolved contract decisions

- Which service owns the authoritative Identity provider and claim mapping.
- Which services require Kafka, Outbox, Redis, or client log ingestion.
- The exact message/event schema and cross-service contract for Profile, Search, and Identity integrations.
- Whether service teams will own idempotency cleanup or rely on a scheduled job outside the template.

## Adoption conditions

Controlled adoption is acceptable only under these rules:

1. Use the template as a reusable technical foundation, not as a production service.
2. Keep optional capabilities disabled by default and enable only when the owning service documents a clear need.
3. Do not claim production readiness for Postgres/Kafka/Redis integrations without an actual service deployment or live test environment.
4. Preserve service-owned Flyway migrations and do not rely on template-only platform paths for business schema.
5. Keep security and privacy defaults conservative. Do not infer universal authentication or automatic redaction beyond the implemented code and tests.
6. Treat distributed-system guarantees as conditional and source-verified, not automatically proven by the presence of the platform capability alone.

## Readiness statement

- Template baseline: READY WITH CONDITIONS
- Local service instantiation: READY WITH CONDITIONS for the Profile Service implementation, pending full Docker-backed integration verification
- Full platform production readiness: NOT CLAIMED
- Controlled adoption: APPROVED for template reuse and service scaffolding when the service remains explicit about enabled capabilities, contracts, and verification gaps
