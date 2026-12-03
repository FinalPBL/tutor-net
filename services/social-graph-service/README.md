# TutorNET Social Graph Service

Owns directional follows and the Connection derived from mutual follows. PostgreSQL stores
the authoritative state and the transactional Outbox for Kafka. See the
[Social Graph architecture and Feed integration test](docs/architecture/social-graph.md).

## Start here

1. Read [`AGENTS.md`](AGENTS.md) before making automated or AI-assisted changes.
2. Read the [documentation entry point](docs/00-start-here/README.md),
   [capability map](docs/00-start-here/template-capability-map.md), and
   [anti-duplication index](docs/00-start-here/do-not-reimplement.md).
3. Use the code-placement matrix before adding code.

## Verify

```cmd
.\mvnw.cmd --version
.\mvnw.cmd -U -B -ntp clean verify
```

Docker is required for Testcontainers integration execution. The migration integration baseline
uses `postgres:18-alpine`; if Docker is unavailable, report that integration verification as
`NOT_RUN`, never as a pass.

## Technical baseline

- Java 21 source target; Spring Boot 4.1.1
- PostgreSQL + Flyway + JPA/Hibernate validation
- inbound JWT resource-server foundation; outbound service-to-service OAuth2 client credentials
  are **FOUNDATION_ONLY** until an actual IdP registration, audience, and scopes exist
- RFC 9457 `ProblemDetail`, request context/MDC, structured logs, metrics/tracing
- CORE TEMPLATE: logging, exception handling, security foundation, request context, validation, configuration, observability, REST conventions, async/scheduling, ETags
- OPTIONAL CAPABILITIES: Idempotency (`platform.idempotency.enabled=true`), Outbox (`platform.messaging.outbox.enabled=true`), Inbox (`platform.messaging.inbox.enabled=true`), Cache (`platform.cache.enabled=true`), Kafka (`platform.messaging.kafka.enabled=true`), Client Log Ingestion (`platform.observability.client-logging.enabled=true`). Core migration (`db/migration/core/V1__init_core.sql`) applies by default; optional database tables (`platform_idempotency_record`, `platform_outbox_event`, `platform_inbox_event`), Spring beans, and JPA entities are loaded and created ONLY when their respective capabilities are enabled (`db/migration/optional/*`).

## Important contracts

- The template's transactional outbox is **at-least-once**, never exactly-once. Its publisher
  preserves raw stored event JSON and fences claims with a token/lease.
- REST idempotency is provisioned platform infrastructure but applies only to operations annotated
  with `@IdempotentOperation`; an `Idempotency-Key` alone does not alter arbitrary mutations.
  See [`docs/api/idempotency.md`](docs/api/idempotency.md).
- Idempotency is not optimistic concurrency. `VersionEtag` is a reusable utility; services own
  their resource/version wiring. See REST conventions.
- Trust proxy forwarding only through deployment/server configuration; application code does not
  trust raw `X-Forwarded-For` as client identity.

- CQRS is a future-service convention, not template runtime infrastructure: where justified it is logical command/query separation using the same service-owned PostgreSQL database. It does not imply separate stores, Kafka, CDC, Event Sourcing, or Outbox. See [`docs/architecture/cqrs.md`](docs/architecture/cqrs.md).

## Local development

Provide a dedicated PostgreSQL database and a Kafka broker. Set the datasource and broker
environment variables from [`.env.example`](.env.example). For authenticated calls, set
`SECURITY_MODE=JWT`, `JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, and `JWT_AUDIENCE` to match Identity.

```cmd
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
```

Do not commit secrets. Copy [`.env.example`](.env.example) only for local use.

## People you may know

When the Neo4j projection is enabled, authenticated learners and tutors can call
GET /api/v1/me/suggestions. A candidate must be two directed FOLLOWS edges from the
viewer. The graph excludes the viewer and accounts they already follow, then orders
candidates by distinct intermediaries and user ID. Social Graph resolves up to 30 ranked
candidates through the Profile directory with the viewer JWT and returns up to 10 visible
cards. Set SOCIAL_GRAPH_PROFILE_URL to the trusted base URL of Profile. Changes become
visible after the Social Graph Kafka projection is updated.

## Contributions

Follow [`CONTRIBUTING.md`](CONTRIBUTING.md). In particular: search/reuse before creating a
capability, retain architecture boundaries, add forward Flyway migrations for applied databases,
update source-anchored docs, and run the complete verification gate before requesting review.
