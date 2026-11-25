# AI-Assisted Development Rules

This repository treats AI changes like any other production change: source evidence, the
smallest justified implementation, meaningful tests, and independent verification are required.

## Required workflow

1. Read [`AGENTS.md`](../../AGENTS.md) and the `docs/00-start-here/` sequence.
2. Search source, tests, migrations, and docs before creating a capability.
3. Reuse or extend an existing technical primitive before introducing a new abstraction.
4. Keep code in its architecture layer; do not shortcut a controller to a repository or outbound
   adapter.
5. Add a behavior test that fails when the required behavior regresses.
6. Update source-anchored docs in the same change.
7. Run the Maven verification command and report exact output status, including Docker-dependent
   tests that could not run.

## Prohibited shortcuts

- Do not fabricate business entities, migrations, identity services, client secrets, OAuth token
  exchange, or external integration details.
- Do not weaken tests, coverage, ArchUnit, security defaults, validation, or error contracts to
  obtain a green result.
- Do not use raw input or raw `X-Forwarded-For` as trusted identity.
- Do not claim technologies imply patterns: Kafka is not automatically EDA; Redis is not
  automatically caching; a table is not proof an active pattern is wired.
- Do not claim idempotency is optimistic concurrency or that at-least-once outbox delivery is
  exactly-once.
- Do not create or use idempotency table (`platform_idempotency_record`), outbox table (`platform_outbox_event`), or inbox table (`platform_inbox_event`), associated Spring beans, or JPA entities unless the service architecture explicitly enables that capability (`platform.idempotency.enabled=true`, `platform.messaging.outbox.enabled=true`, or `platform.messaging.inbox.enabled=true`). Core database baseline (`db/migration/core`) applies by default; optional capability migrations (`db/migration/optional/*`), beans, and JPA entities are loaded/created only when enabled.
- Do not claim CQRS is implemented because handlers use `GET`/`POST` or command/query names. The
  template has no CQRS runtime/types, read/write stores, or projection pipeline; follow
  [`cqrs.md`](../architecture/cqrs.md) for the locked future-service convention and ADR guardrails.

- Do not infer two stores, buses, Kafka synchronization, CDC, Event Sourcing, Transactional Outbox, or projection workers from the word `CQRS`. First determine whether command/query models actually need separation; then default to logical/single-store CQRS using the same service-owned PostgreSQL database. Read, search, trace, reuse, place by responsibility, and create only last. See [`cqrs.md`](../architecture/cqrs.md).

## Evidence vocabulary

Use `IMPLEMENTED_IN_TEMPLATE` only for reusable code proven by source and tests.
Use `FOUNDATION_ONLY` when a primitive exists but service-specific wiring is required.
Use `NOT_RUN` for unavailable external verification, never `PASS` by inference.
