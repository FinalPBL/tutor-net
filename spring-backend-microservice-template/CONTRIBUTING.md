# Contributing

## Before coding

1. Read [`AGENTS.md`](AGENTS.md) and `docs/00-start-here/` in its stated order.
2. Search source, tests, migrations, and docs using at least two relevant terms before creating a
   class, property, table, event field, or technical mechanism.
3. Classify the change: **reuse**, **extend**, **compose**, **replace with justification**, or
   **create**. Creation is the last option.

## Placement and boundaries

- `domain` is pure Java: no Spring, JPA, servlet, Kafka, Redis, or adapter dependencies.
- `application` uses domain and ports only; it does not use adapter implementations, JPA/Spring
  Data, or Kafka APIs.
- REST/message/WebSocket entry points are `adapter.in`; persistence/HTTP/messaging/cache
  implementations are `adapter.out`.
- `platform` contains reusable technical infrastructure only, never business/TutorNET concepts.
- Controllers are thin and do not call repositories or outbound adapters directly.

- For a justified CQRS service, use the logical/single-store convention in `docs/architecture/cqrs.md`: commands and queries remain application responsibilities and share that service's authoritative database by default. Do not add a second store, generic bus, Kafka synchronization, CDC, Event Sourcing, or Outbox merely because CQRS is mentioned.

## Data and integration changes

- Treat Flyway migrations as append-only after they may have been applied; add a forward migration.
- Use the outbox/inbox foundations for reliable at-least-once event publication/consumption. Do
  not claim exactly-once delivery.
- Opt an endpoint into idempotency explicitly with the existing `@IdempotentOperation`; do not
  create a second mechanism or global keyed-mutation behavior.
- Reuse `ApiProblemFactory`, `RequestContextHolder`, `IdGenerator`, and the UTC `Clock` bean.
- Do not log secrets, credentials, access tokens, passwords, or raw untrusted input.

## Tests and documentation

- Add meaningful behavior tests before implementation where feasible; preserve existing assertions.
- Extend ArchUnit rules rather than bypassing boundaries.
- Keep JaCoCo's 60% instruction threshold unchanged.
- Update all affected source-anchored docs, capability map, recipes, and anti-duplication index in
  the same change. Mark unavailable/extension-only behavior `FOUNDATION_ONLY`.

## Verification before review

```cmd
.\mvnw.cmd --version
.\mvnw.cmd -U -B -ntp clean verify
git -C D:\tutor-net diff --check -- spring-backend-microservice-template
git -C D:\tutor-net status --short -- spring-backend-microservice-template
```

Report Testcontainers as `NOT_RUN` if Docker is unavailable. Do not commit or push without explicit
authorization.
