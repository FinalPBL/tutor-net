# AGENTS.md — AI Coding Agent Bootstrap Contract

This file is the **AI entry point** for the **Social Content Service** business service.
Read this file **completely** before any other action.

---

## MANDATORY READING ORDER

Before writing a single line of code, read these files IN ORDER:

1. **This file** (AGENTS.md)
2. ``docs/00-start-here/README.md`` — orientation and decision ladder
3. ``docs/00-start-here/template-capability-map.md`` — what platform capabilities already exist
4. ``docs/00-start-here/do-not-reimplement.md`` — anti-duplication index
5. ``docs/00-start-here/code-placement-matrix.md`` — where code belongs
6. ``docs/architecture/cqrs.md`` when evaluating command/query separation
7. ``docs/recipes/README.md`` when a matching recipe exists
8. ``docs/ai-development/ai-coding-rules.md`` for AI-assisted changes
9. The specific files involved in the feature you are implementing

---

## HARD RULES (non-negotiable)

### Search Before Create
- **Never claim a capability does not exist** before searching the repository with at least two different search terms.
- **Never create a class, config property, table, or event field** without first checking source, test, and migration files.
- **Never duplicate a technical utility** because a package was missed.

### Architecture Boundaries
- **Never bypass application ports for convenience.** Flow: ``Controller → Use Case (via port) → Adapter → Repository/External``.
- **Never call JpaRepository directly from a REST controller.** Enforced by ArchUnit.
- **Never put Spring/JPA/Kafka/Redis concepts in the domain package.** Domain is pure Java.
- **Never put business logic in controllers.** Controllers are thin adapters.
- **Never call adapter.out code from adapter.in code.** Enforced by ArchUnit.

### Infrastructure Reuse
- **Never create a second ``RequestContext`` / correlation mechanism** — use ``RequestContextHolder``.
- **Never create a second error envelope** — use ``ProblemDetail`` via ``ApiProblemFactory``.
- **Never create a second ID abstraction** — use ``IdGenerator`` / ``RandomUuidGenerator``.
- **Never create a second clock abstraction** — use the ``Clock`` bean from ``TimeConfiguration``.
- **Never publish reliable domain events using ad-hoc DB-then-Kafka** — use the Outbox when at-least-once reliability is required.
- **Never infer CQRS from HTTP verbs or command/query names.** No CQRS runtime/types, read/write stores, or projection pipeline is implemented; follow ``docs/architecture/cqrs.md`` before future service-specific adoption.
- **Never create a second idempotency mechanism** — use ``IdempotencyFilter`` + ``IdempotencyStore`` and opt individual MVC operations in with ``@IdempotentOperation`` only when replay is safe.
- **Never confuse idempotency with optimistic concurrency.** Reuse ``VersionEtag`` for service-owned ETag/If-Match handling.
- **Do not create or use idempotency table, outbox table, or inbox table**, associated Spring beans, or JPA entities unless the service architecture explicitly enables that capability (``platform.idempotency.enabled=true``, ``platform.messaging.outbox.enabled=true``, or ``platform.messaging.inbox.enabled=true``). Core migrations run by default; optional migrations, beans, and JPA entities are loaded only when enabled.

### Service Boundaries
- **Never import another service's JPA entities or persistence internals.** Cross-service interaction uses REST or integration events only.
- **Never share a database with another service.** This service owns its schema exclusively.
- **Never enable optional capabilities by assumption.** Outbox, Inbox, Idempotency, Cache, Kafka are disabled by default; enable explicitly per product requirement.
- **Never place business schema migrations in the golden template.** Migrations belong here in ``src/main/resources/db/migration/``.
- **Never create generic CRUD bases** (``BaseController``, ``BaseService``, ``GenericRepository<T>``).
- **Never create shared business-domain JARs.** Use REST contracts or event schemas.

### Safety
- **Never weaken security** (never change ``DENY_ALL`` mode without explicit product decision).
- **Never weaken tests** (do not delete, disable, or mock away meaningful assertions).
- **Never weaken JaCoCo thresholds** (minimum 60% instruction coverage).
- **Never weaken ArchUnit rules** to make a build pass.
- **Never log secrets**, access tokens, client secrets, or passwords.
- **Never claim exactly-once Kafka delivery** without 2PC or Kafka Transactions configuration.

### Verification
- **Never claim the build passes** without running the Maven Wrapper clean verify command for the current OS.
- **Never commit or push** without explicit authorization.

---

## IMPLEMENTATION WORKFLOW

For every feature request:

``````
1. READ  → docs/00-start-here/ files
2. SEARCH → existing capability (by concept, interface, implementation, config, test)
3. CLASSIFY → REUSE | EXTEND | COMPOSE | REPLACE_WITH_JUSTIFICATION | CREATE
4. PLAN  → identify affected files and layer placement
5. CODE  → minimum justified change
6. TEST  → add/update tests covering new behavior
7. VERIFY → Maven Wrapper -U -B -ntp clean verify (must pass, 0 failures)
``````

CREATE is the last option. REUSE is the first.

---

## CODE PLACEMENT RULE

Ask: **WHAT RESPONSIBILITY DOES THIS CODE HAVE?**

| Responsibility | Package |
|---|---|
| Domain invariant / Entity / Value Object | ``domain`` |
| Use case / application orchestration | ``application.usecase`` |
| Inbound application contract | ``application.port.in`` |
| Outbound dependency contract | ``application.port.out`` |
| REST controller | ``adapter.in.web`` |
| Kafka/event consumer | ``adapter.in.messaging`` |
| JPA persistence adapter | ``adapter.out.persistence`` |
| Outbound REST integration | ``adapter.out.http`` |
| Kafka publisher adapter | ``adapter.out.messaging`` |
| Cross-cutting reusable technical infrastructure | ``platform`` |
| Flyway migration | ``resources/db/migration`` |

If unsure: read ``docs/00-start-here/code-placement-matrix.md``.

---

## DEPENDENCY RULES (enforced by ArchUnit)

``````
domain
  └── NO Spring, NO JPA, NO HTTP, NO Kafka, NO Redis

application
  └── domain + ports only
  └── NO direct JpaRepository
  └── NO direct KafkaTemplate
  └── NO adapter implementations

adapter.in
  └── calls application ports
  └── NO adapter.out dependencies

adapter.out
  └── implements application outbound ports
  └── NO adapter.in dependencies

platform
  └── reusable technical infrastructure only
  └── NO business domain code
``````

---

## FORBIDDEN ABSTRACTIONS

Do not create any of these without at least two concrete justified usages:
- ``BaseController``, ``BaseService``, ``GenericRepository<T>``
- Generic CRUD engine or massive ``BaseEntity``
- Generic Saga engine
- Distributed-lock-by-default
- Retry-everything interceptor
- Cache-everything abstraction

---

## NAVIGATION

| Need | Go to |
|---|---|
| What capabilities exist | ``docs/00-start-here/template-capability-map.md`` |
| Anti-duplication lookup | ``docs/00-start-here/do-not-reimplement.md`` |
| Where code belongs | ``docs/00-start-here/code-placement-matrix.md`` |
| Architecture rules | ``docs/architecture/`` |
| REST patterns | ``docs/api/`` |
| Persistence & Messaging | ``docs/messaging/`` |
| Security rules | ``docs/security/`` |
| Testing strategy | ``docs/testing/`` |
| Step-by-step recipes | ``docs/recipes/`` |
| AI-specific contracts | ``docs/ai-development/ai-coding-rules.md`` |

---

## SERVICE CONSTRAINT

This is the **Social Content Service** business service. The following MUST NOT enter this service:
- Platform infrastructure code that belongs in the golden template
- Business entities from other TutorNET services (use REST or events)
- Another service's Flyway migrations or JPA schema
- Actual secrets or credentials