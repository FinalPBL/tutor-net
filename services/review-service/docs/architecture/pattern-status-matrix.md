# Pattern Status Matrix

**Status is based on both canonical pattern definitions and actual template source.**

Status definitions:
- `IMPLEMENTED_IN_TEMPLATE` — reusable source behavior implements the pattern
- `FOUNDATION_ONLY` — a primitive/hook exists; service-specific work is still needed
- `SERVICE_SPECIFIC` — should be decided/implemented per service
- `DEPLOYMENT_CONCERN` — primarily infrastructure/platform topology concern
- `NOT_SELECTED` — intentionally not implemented in this generic template

> A technology does not automatically imply a pattern. Kafka is not automatically Event-Driven Architecture; Redis is not automatically caching; an Outbox table is not automatically active Outbox usage.

---

## Data / Decomposition

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| Database per Service | FOUNDATION_ONLY | PostgreSQL/Flyway is service-local. Each deployed service owns its authoritative DB/schema; no cross-service direct reads, shared CQRS database, or cross-service foreign keys. |
| API Composition | SERVICE_SPECIFIC | `RestClient` exists, but aggregation orchestration is a service endpoint decision. |
| CQRS runtime infrastructure | NOT_SELECTED | No reusable CQRS runtime implementation exists. A future service may selectively adopt the documented logical/single-store convention: distinct application responsibilities can share that service-owned store. No `CommandBus`, `QueryBus`, projection pipeline, or separate command/read stores are provided or implied. HTTP method choice alone is not CQRS. See [`cqrs.md`](cqrs.md). |
| Materialized Read Model | SERVICE_SPECIFIC | Redis/cache foundation exists, but no independent read-model pipeline. A materialized projection or physically separate store is not implied by logical/single-store CQRS. |
| Event Sourcing | NOT_SELECTED | No event store or aggregate replay mechanism. |

## Distributed Transaction / Reliability

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| Transactional Outbox | OPTIONAL_CAPABILITY | `OutboxService`, `OutboxPersistenceService`, `OutboxPublisherJob`, `platform_outbox_event`; table, beans, JPA entities, and migration (`db/migration/optional/outbox`) are created and active only when `platform.messaging.outbox.enabled=true`; raw-payload publication, claim-token/lease fencing, at-least-once semantics |
| Inbox / Idempotent Consumer | OPTIONAL_CAPABILITY | `InboxService`, `platform_inbox_event`; table, beans, JPA entities, and migration (`db/migration/optional/inbox`) are created and active only when `platform.messaging.inbox.enabled=true`; service wires consumer flow |
| REST Idempotency | OPTIONAL_CAPABILITY | `IdempotencyFilter` + `IdempotencyStore`; table, beans, JPA entities, and migration (`db/migration/optional/idempotency`) are created and active only when `platform.idempotency.enabled=true`; explicit `@IdempotentOperation` opt-in, scoped DB uniqueness, bounded raw-body SHA-256 replay/conflict handling |
| ETag / optimistic concurrency | FOUNDATION_ONLY | `VersionEtag` and RFC 9457 412/428 exception mapping exist; aggregate version and endpoint response/precondition wiring remain service-specific |
| Saga | NOT_SELECTED | No generic saga engine; compensation is service-specific |
| Choreography | SERVICE_SPECIFIC | Kafka EventEnvelope foundation exists; event collaboration is domain/service design |
| Orchestration | SERVICE_SPECIFIC | Application use-case structure can host orchestration; no generic engine |
| 2PC | NOT_SELECTED | Deliberately absent; Outbox provides at-least-once instead |
| Reservation / Compensation | SERVICE_SPECIFIC | Business-domain process, not technical template primitive |

## Resilience

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| Timeout | IMPLEMENTED_IN_TEMPLATE | `HttpClientProperties`, JDK HttpClient request factory; 2s connect / 5s read defaults |
| Retry | FOUNDATION_ONLY | Resilience4j dependency available; retry policy must be justified per integration |
| Circuit Breaker | FOUNDATION_ONLY | `CircuitBreakerExecutor` / Spring Cloud CircuitBreaker present; no blanket policy |
| Bulkhead | FOUNDATION_ONLY | Bounded async executor provides local bulkhead; Resilience4j bulkhead needs service configuration |
| Fallback | SERVICE_SPECIFIC | Fallback must preserve business semantics; no generic fallback |

## Communication

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| Request/Response | IMPLEMENTED_IN_TEMPLATE | REST MVC inbound and `RestClient` outbound |
| One-Way Messaging | FOUNDATION_ONLY | Kafka publisher / EventEnvelope available; consumers are service-specific |
| Publish/Subscribe | FOUNDATION_ONLY | Kafka topic publisher foundation exists; subscription topology is service-specific |

## Infrastructure

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| API Gateway | DEPLOYMENT_CONCERN | No gateway in app code; should be deployed separately |
| Sidecar | DEPLOYMENT_CONCERN | Container topology decision, not Java source capability |
| Service Mesh | DEPLOYMENT_CONCERN | mTLS/routing/observability belongs in platform topology, not application code |

## Process / Security

| Pattern | Status | Evidence / Rationale |
|---|---|---|
| Contract-first API | FOUNDATION_ONLY | Springdoc/OpenAPI configurable; formal API-first workflow is a service/team decision |
| Rate Limiting | FOUNDATION_ONLY | Client-log endpoint has local `ClientLogRateLimiter`; general API rate limiting is gateway/deployment concern |
| Token Bucket | NOT_SELECTED | No generic token bucket; the client-log limiter is bounded local infrastructure, not a universal policy |
| Resource Server / JWT Validation | IMPLEMENTED_IN_TEMPLATE | `SecurityConfiguration`, `JwtDecoder`, `SpringSecurityCurrentActorProvider` |
| OAuth2 Client Credentials | FOUNDATION_ONLY | `RestClientConfiguration` is the technical extension point; no IdP/client-registration decision is encoded |

## Canonical References

- Chris Richardson, *Microservices Patterns* — distributed data, Outbox, Saga, API Composition
- [Microsoft Azure, CQRS pattern](https://learn.microsoft.com/azure/architecture/patterns/cqrs) — command/query responsibility segregation
- [Martin Fowler, CQRS](https://martinfowler.com/bliki/CQRS.html) — command/query responsibility segregation
- Michael Nygard, *Release It!* — circuit breaker and stability patterns
- Spring Framework / Spring Security official documentation — HTTP client and OAuth2 behavior
- Apache Kafka official documentation — producer/consumer semantics
