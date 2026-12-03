# Clean Architecture and DDD

## Architecture Baseline

This template is built on **Clean Architecture / Ports and Adapters** principles with a **DDD-ready** package structure.

These are complementary, not the same concept:
- **Clean Architecture** describes dependency direction rules: inner layers (domain, application) do not depend on outer layers (adapters, infrastructure).
- **Ports and Adapters (Hexagonal Architecture)** describes the boundary mechanism: the application communicates with the outside world through ports (interfaces) implemented by adapters.
- **DDD** provides strategic and tactical patterns for domain modeling: bounded contexts, aggregates, entities, value objects, domain events, repositories.
- **Clean Code** is a set of coding discipline principles (naming, function size, single responsibility) — it is **not** an architectural pattern.

---

## Dependency Direction

```
            Domain (innermost)
               ↑
           Application
          (use cases + ports)
               ↑           ↑
        Adapters (in)   Adapters (out)
               ↑           ↑
           Platform (technical infrastructure)
               ↑
         External world (DB, Kafka, HTTP, Redis)
```

Inner layers define contracts. Outer layers implement them.

**The domain never depends on anything except itself.**

---

## Package Structure and Layer Mapping

```
com.tutornet.socialcontent
  domain/          ← Domain model (entities, value objects, domain events, business rules)
  application/
    port/in/       ← Inbound ports (command/query interfaces called by adapters.in)
    port/out/      ← Outbound ports (interfaces implemented by adapters.out)
    usecase/       ← Use case implementations (orchestrate domain + ports)
  adapter/
    in/web/        ← REST controllers (call application.port.in)
    in/messaging/  ← Kafka consumers
    in/websocket/  ← WebSocket endpoints
    out/persistence/ ← JPA persistence adapter (implements application.port.out)
    out/http/      ← HTTP integration adapter (implements application.port.out)
    out/messaging/ ← Kafka publisher adapter (implements application.port.out)
    out/cache/     ← Cache adapter (implements application.port.out)
  platform/        ← Reusable cross-cutting technical infrastructure
  infrastructure/  ← Reserved (deployment/config infrastructure if needed)
```

---

## CQRS Clarification

CQRS is a future service-specific application-use-case convention, not reusable template runtime infrastructure, a replacement for Clean Architecture, or a requirement for separate databases. Where justified, command and query inbound ports/use cases may be logically distinct while using one service-owned PostgreSQL database and the same tables. Commands preserve invariants and transaction boundaries; queries do not mutate and may return DTO projections. HTTP `GET`/`POST` alone is not CQRS. See [`cqrs.md`](cqrs.md).

---

## DDD Readiness

The template provides the structural preconditions for DDD:
- Clean domain package with no framework contamination
- Application layer for use-case orchestration
- Outbound port interfaces that decouple domain from persistence
- `IdGenerator` for entity ID generation
- `Clock` bean for deterministic timestamps

DDD tactical patterns (Aggregate, Entity, Value Object, Domain Event, Repository interface) are to be implemented **per service** in the `domain` package. This template does not prescribe a specific DDD framework.

---

## Bounded Context

Each microservice IS a bounded context. Services must:
- Have their own database (Database per Service pattern)
- Communicate through events or APIs — never through shared databases
- Define their own domain model — no shared domain JAR

---

## Current Template Status

The template currently has placeholder packages for domain, application, and most adapters. The business layer is intentionally empty — this is correct. The `platform/` contains all reusable technical infrastructure.

As a service is built on this template:
1. Domain concepts go in `domain/`
2. Use cases go in `application/usecase/`
3. Ports are defined in `application/port/in/` and `application/port/out/`
4. Adapters implement those ports in `adapter/out/`
5. Controllers call port interfaces in `adapter/in/web/`

---

## Further Reading

- `docs/architecture/dependency-rules.md`
- `docs/architecture/package-structure.md`
- `docs/architecture/transaction-boundaries.md`
- `docs/architecture/pattern-status-matrix.md`
- Robert C. Martin, *Clean Architecture*, 2017
- Alistair Cockburn, *Hexagonal Architecture*, 2005
- Eric Evans, *Domain-Driven Design*, 2003
