# CQRS: Logical / Single-Store Convention

## Status

The template has **no reusable CQRS runtime infrastructure**: there is no `CommandBus`, `QueryBus`, handler registry, read/write data source, projection pipeline, or business command/query model in source. Accordingly, the pattern matrix keeps CQRS runtime infrastructure `NOT_SELECTED`.

This document instead locks the **future service convention**: where a service deliberately needs CQRS, use logical/single-store CQRS unless a later architecture decision proves physical separation necessary.

## Canonical Meaning

CQRS separates the responsibilities and models used to update state from those used to read it. The [Microsoft Azure Architecture Center CQRS pattern](https://learn.microsoft.com/azure/architecture/patterns/cqrs) describes separate read and update operations/models. [Martin Fowler's CQRS article](https://martinfowler.com/bliki/CQRS.html) describes separating command and query responsibilities. Physical read/write database separation is not a defining requirement.

**Command Query Separation (CQS)** is a lower-level principle: an operation either changes state or returns information without changing state. **CQRS** is an intentional application-model choice. Ordinary REST `GET` and `POST` routing alone is not CQRS.

## Project Decision

For an ordinary TutorNET service that deliberately separates command and query responsibilities:

```text
one bounded context / one service
    -> one authoritative, service-owned PostgreSQL database
```

The command side and query side may share that service's database and its business tables. Separation occurs in responsibility, model, and access path—not by automatically adding a second store.

```text
Controller -> Command Use Case -> Domain -> Write Port -> Persistence Adapter
Controller -> Query Use Case   -> Query Port / Read Access -> Persistence Adapter
                                      \              /
                                  same service-owned PostgreSQL database
```

The existing `application/port/in/`, `application/usecase/`, `application/port/out/`, `adapter/in/`, and `adapter/out/` layout is the Clean Architecture foundation for a concrete service. It is not, by itself, a CQRS implementation.

## Command and Query Rules

A command models business intent and may validate intent, load aggregates, enforce invariants, make state transitions, own an application transaction, and persist through a write-oriented outbound port. It may return the minimal identifier, operation result, or version reference required by its contract. An Outbox record is required only when a local mutation must reliably publish an important integration event.

A query retrieves information and must not mutate business state. It may use read DTOs, projections, query ports, optimized SQL/JPA projections, or read-specific persistence methods where justified. It need not reconstruct a full DDD aggregate merely to serve a projection.

## Database per Service

Single-store CQRS means one store **for that service**, never one shared TutorNET database. No service may read another service's PostgreSQL database directly; no common CQRS database or cross-service foreign keys are allowed.

## Selective Use and Trade-off

CQRS is a tool, not a repository-wide rule. Use it where write invariants/state transitions and read representation meaningfully differ, where read needs would distort aggregate design, or where query optimization is justified. Do not add ceremony for simple technical CRUD or configuration behavior where one model is sufficient.

Logical/single-store CQRS can clarify intent, invariants, read DTOs, and application placement without prematurely introducing synchronization, projection lag, eventual consistency, duplicated schemas/migrations, recovery workflows, monitoring, and separate operational ownership. Its deliberate trade-off is less independent read/write scaling and storage optimization than a physical split.

## Separate Decisions

CQRS does **not** imply Event Sourcing, Kafka or Event-Driven Architecture, Transactional Outbox, CDC, a replica, a separate read microservice, a second physical store, or a generic `CommandBus`/`QueryBus`/MediatR-like framework. A future Search, Feed, or materialized read projection is a separate system-level architecture decision and does not prove that ordinary services need two-store CQRS.

## Escalation

A service may adopt physically separated read/write stores only through an explicit architecture decision supported by measurable requirements—for example, materially different read/write scaling, query load harming transactions, a fundamentally different required representation, a latency objective, or independent read-store availability.

That decision must define synchronization, consistency and stale-read behavior, rebuild strategy, duplicate handling, failure recovery, observability, and operational ownership.

## Relationship to Clean Architecture and DDD

Clean Architecture remains responsible for dependency direction, and DDD remains responsible for domain concepts, aggregates, and invariants. CQRS only influences how a service models application read/write responsibilities. Sharing a database never permits query or persistence code to depend on a controller.

See [`clean-architecture-and-ddd.md`](clean-architecture-and-ddd.md), [`dependency-rules.md`](dependency-rules.md), and [`transaction-boundaries.md`](transaction-boundaries.md).

## Agent Gate

On a CQRS request, first determine the level of separation. The default is selective logical command/query separation with the same service-owned database.

Before creating code, inspect existing packages, ports, use cases, adapters, the capability map, architecture docs, and anti-duplication index. Classify the change as `REUSE`, `EXTEND`, `COMPOSE`, `REPLACE_WITH_JUSTIFICATION`, or `CREATE`; creation is last.

Do not automatically introduce `ReadDatabase`, `WriteDatabase`, `ReadDataSource`, `WriteDataSource`, a second PostgreSQL instance, Kafka synchronization, CDC, an event store, a projection worker, `CommandBus`, `QueryBus`, or a generic handler framework. Each requires a separate evidence-based requirement.

## References

- Microsoft Azure Architecture Center, [CQRS pattern](https://learn.microsoft.com/azure/architecture/patterns/cqrs)
- Martin Fowler, [CQRS](https://martinfowler.com/bliki/CQRS.html)
