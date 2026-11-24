# Code Placement Matrix

**Rule: Place code by responsibility, not by convenience.**

Before adding a class, file, or package, answer: **WHAT RESPONSIBILITY DOES THIS CODE HAVE?**

---

## Primary Placement Rules

| Code Responsibility | Correct Package | Wrong Packages |
|---|---|---|
| Domain invariant, Entity, Value Object, business rule | `domain` | platform, adapter, application |
| Business use case orchestration | `application.usecase` | domain, platform, adapter |
| Inbound contract (Command, Query, DTO interface) | `application.port.in` | adapter, domain, platform |
| Outbound contract (Port interface) | `application.port.out` | domain, adapter |
| REST controller (HTTP only, thin) | `adapter.in.web` | platform, application, domain |
| Kafka/messaging consumer | `adapter.in.messaging` | platform, domain |
| WebSocket endpoint | `adapter.in.websocket` | platform, domain |
| JPA entity + repository implementation | `adapter.out.persistence` | platform, domain |
| Outbound HTTP adapter implementation | `adapter.out.http` | platform, domain |
| Kafka publisher adapter | `adapter.out.messaging` | platform, domain |
| Cache adapter implementation | `adapter.out.cache` | platform, domain |
| Cross-cutting technical infrastructure | `platform` | domain, application, adapter |
| Flyway migration | `src/main/resources/db/migration/core` (baseline) or `src/main/resources/db/migration/optional/*` (optional capabilities enabled via config) | anywhere else |

---

## Domain Package Rules

The `domain` package MUST contain:
- Business entities and aggregates
- Value objects
- Domain events
- Business invariants and rules
- Pure business interfaces

The `domain` package MUST NOT contain:
- Any Spring annotation (`@Component`, `@Service`, `@Repository`, etc.)
- Any JPA annotation (`@Entity`, `@Column`, etc.)
- Any HTTP/REST concept (`HttpServletRequest`, `ResponseEntity`, etc.)
- Any Kafka, Redis, or external infrastructure import
- Any reference to application, adapter, or platform packages

**Enforced by ArchUnit**: `domainIsFrameworkIndependent` test.

---

## Application Package Rules

The `application` package MUST contain:
- Use case implementations
- Inbound port interfaces (commands, queries)
- Outbound port interfaces (persistence, messaging, HTTP contracts)

For deliberate logical/single-store CQRS, concrete command and query contracts remain in `application.port.in`, implementations remain in `application.usecase`, and persistence access stays behind `application.port.out`. This does not require a universal package split, a second database, or a generic dispatcher.

The `application` package MUST NOT contain:
- JPA repository calls
- KafkaTemplate calls
- RestClient / HTTP implementation details
- Spring Web / Servlet imports
- Spring Security imports

**Enforced by ArchUnit**: `applicationDoesNotDependOnOuterLayers` test.

---

## Adapter Isolation Rules

- `adapter.in` code must NEVER import `adapter.out` packages
- `adapter.out` code must NEVER import `adapter.in` packages
- Controllers must reside in `adapter.in.web` (enforced by `controllersLiveInInboundWebAdapter` test)
- Use cases must reside in `application.usecase` (enforced by ArchUnit)

**Enforced by ArchUnit**: Two ArchUnit tests.

---

## Platform Package Rules

The `platform` package is for **reusable technical infrastructure only**.

It MUST NOT become:
- A business logic dumping ground
- A place for TutorNET domain code
- A generic engine for patterns not yet needed (Saga, `CommandBus`, `QueryBus`, handler registry, or shared projection engine; see [`../architecture/cqrs.md`](../architecture/cqrs.md))

New platform code requires:
- At least one concrete, current justified usage
- No business domain concept (Tutor, Learner, Offer, etc.)
- No layer boundary violation

---

## Decision Examples

| "I need to..." | Correct placement |
|---|---|
| Define what an Order is | `domain` |
| Validate an Order's invariants | `domain` |
| Coordinate creating an Order (steps) | `application.usecase` |
| Accept a "create order" HTTP request | `adapter.in.web` |
| Save an Order to PostgreSQL | `adapter.out.persistence` |
| Publish an "OrderCreated" event to Kafka | `adapter.out.messaging` |
| Fetch a product catalog from another service | `adapter.out.http` |
| Manage JWT authentication | `platform.security` |
| Generate a UUID | `platform.id` |
| Format structured log events | `platform.logging` |
| Apply circuit breaker to an outbound call | `platform.resilience` |
| Handle HTTP idempotency | `platform.idempotency` |
| Cache reference data | Use `@Cacheable` annotation |

---

## What Goes in `platform` vs `adapter.out`

| Code | Package |
|---|---|
| `RestClient` bean configuration | `platform.httpclient` |
| Specific HTTP call to UserService | `adapter.out.http` |
| `KafkaEventPublisher` (generic publisher) | `platform.messaging` |
| Specific "publish OrderCreated" adapter | `adapter.out.messaging` |
| Outbox infrastructure (tables, job, poller) | `platform.persistence.outbox` |
| "Save order created event to outbox" | `adapter.out.persistence` or a dedicated outbox adapter |

---

## Adding a New Capability to `platform`

Required checklist:
- [ ] At least 2 services will use this (not speculative)
- [ ] It is purely technical (no domain concept)
- [ ] Existing platform code cannot be reused or composed
- [ ] All layer boundary rules are preserved
- [ ] Tests are added
- [ ] `docs/00-start-here/template-capability-map.md` is updated
- [ ] `docs/00-start-here/do-not-reimplement.md` is updated
