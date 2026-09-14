# Tutor Net Backend — Architecture Charter

## Architectural style

Tutor Net Backend uses:

- Spring Boot;
- Spring Modulith modular monolith;
- Domain-Driven Design;
- Clean Architecture;
- REST API.

The top level is bounded-context-first. The current product structure is:

    com.tutornet
    ├── identity
    │   ├── domain
    │   │   ├── model
    │   │   └── repository
    │   ├── application
    │   │   ├── command
    │   │   ├── dto
    │   │   ├── policy
    │   │   ├── port/out
    │   │   ├── service
    │   │   └── usecase
    │   ├── infrastructure
    │   └── presentation
    └── platform

Do not create global application-wide folders such as `controller/`, `service/`, `repository/`, or `entity/` at the project root.

## Dependency direction

Allowed conceptual dependency direction:

    presentation -> application -> domain
    infrastructure -> application/domain

Additional enforced rules:

- `domain` has no Spring/Jakarta/platform dependency;
- presentation enters Identity through `application.usecase`;
- presentation must not depend on `application.service`, `application.port.out`, or infrastructure;
- application must not import infrastructure, presentation, Spring MVC/Data/Security, servlet APIs, or platform HTTP code;
- infrastructure must not import presentation;
- application-owned technology contracts live in `application.port.out`;
- DDD repository contracts live in `domain.repository` and are implemented in infrastructure.

Spring transaction/component annotations are permitted in the application layer as a pragmatic transaction-boundary mechanism. Delivery/persistence framework APIs are not.

## Use-case rule

Do not recreate a generic god `AuthenticationService`.

Each accepted application action gets an explicit executable use case under `identity.application.usecase`. Shared application collaborators may live under `identity.application.service`, but presentation must never call them directly.

Current Identity entry points include login, refresh-token rotation, logout, logout-all, password change, access-token authentication, permission lookup, and security-profile lookup.

## DDD rules

A folder named `domain` is not sufficient to claim DDD.

Use domain objects for behavior and invariants where real rules exist. Persistence entities are infrastructure models, never domain models by definition. Do not keep unused value objects or empty domain-service folders merely to make the package tree look "DDD".

## Bounded contexts

A new business capability does not automatically become a bounded context.

Before adding a new top-level business module:

1. Clarify the use case and terminology.
2. Search the repository semantically.
3. Determine whether an existing bounded context owns the capability.
4. Identify invariants and transaction boundaries.
5. Only then propose a new context.

Do not create empty `social`, `learning`, `booking`, `recommendation`, or other speculative modules.

## Cross-module interaction

Do not import another bounded context's infrastructure or persistence internals.

Prefer:

- explicit module/application APIs for synchronous interaction;
- domain/application events for decoupled reactions;
- IDs/value objects rather than sharing persistence entities.

## Shared code

Do not create a generic `shared`, `common`, `utils`, or `foundation` dumping ground. Cross-cutting technical concerns belong in `platform` only when they are genuinely application-wide and technical.

## Pre-write semantic reconnaissance

Before production mutation, the implementing agent must determine:

- target symbol(s);
- whether equivalent behavior already exists;
- references/callers;
- owning bounded context/module;
- related tests.

Serena is the preferred semantic navigation layer when available.
