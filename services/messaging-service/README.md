# Messaging Service

1:1 chat between matched users. Messages live in Firestore; this service only decides who may chat and signs
clients into Firebase ([ADR 0002](../../docs/adr/0002-messaging-firestore.md)).

| Endpoint | What it does |
|---|---|
| `POST /api/v1/conversations` `{peerUserId}` | Opens (201) or returns (200) the pair's conversation. 403 if Marketplace says they are not matched, 503 if Marketplace or Firebase is down. |
| `GET /api/v1/conversations` | The caller's conversations: `id`, `peerUserId`, `createdAt`. |
| `POST /api/v1/chat-token` | `{token}` for Firebase `signInWithCustomToken`. |

Client flow: get the token and sign in, then send messages through
`POST /api/v1/conversations/{conversationId}/messages` with a client-generated `messageId` and `text`.
The service writes the message and its durable dispatch record atomically in Firestore, then relays an
IDs-only event through the PostgreSQL outbox. Retrying the same ID and content is idempotent; reusing an ID
with changed content returns 409. Clients may read `conversations/{id}/messages` and update
`conversations/{id}/reads/{uid}` (`lastReadAt`); [Firestore rules](firebase/firestore.rules) prevent direct
client message writes.

Reliable dispatch requires `platform.messaging.outbox.enabled=true` and the configured messaging event
topic. Firestore and PostgreSQL do not share a transaction: a recovery worker retries pending Firestore
dispatch records when PostgreSQL enqueue fails.

Config: `FIREBASE_ENABLED=true`, `FIREBASE_PROJECT_ID`, `FIREBASE_CREDENTIALS_FILE` (service-account JSON, or
Application Default Credentials), `MARKETPLACE_BASE_URL`. With Firebase off, the chat endpoints answer 503.

Local emulator configuration is explicit and isolated: `firebase/firebase.json` uses project `demo-tutornet`,
Authentication `127.0.0.1:9099` (NEW CONFIG), and Firestore `127.0.0.1:8085` (NEW CONFIG). The Admin SDK
uses `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099` and `FIRESTORE_EMULATOR_HOST=127.0.0.1:8085`; these
variables are local-runtime inputs only and must never be set in production. The local client must connect to
both emulators explicitly before `signInWithCustomToken` or Firestore listeners; no cloud project or service
account is used by this path.

Rules: `cd firebase && npm ci && npm test` (emulator, needs Java 21). Deploy them with
`npx firebase deploy --only firestore:rules --project <id>`.

---

# Spring Backend Microservice Template

Business-free Spring Boot 4.1 / Java 21 foundation for a backend microservice. It supplies
reusable technical infrastructure, not TutorNET or other business-domain code.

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
- OPTIONAL CAPABILITIES: Idempotency (`platform.idempotency.enabled=true`), Outbox (`platform.messaging.outbox.enabled=true`), Inbox (`platform.messaging.inbox.enabled=true`), Cache (`platform.cache.enabled=true`), Kafka (`platform.messaging.kafka.enabled=true`). Core migration (`db/migration/core/V1__init_core.sql`) applies by default; optional database tables (`platform_idempotency_record`, `platform_outbox_event`, `platform_inbox_event`), Spring beans, and JPA entities are loaded and created ONLY when their respective capabilities are enabled (`db/migration/optional/*`).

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

Use [`compose.yaml`](compose.yaml) for local infrastructure if appropriate:

```cmd
docker compose up -d
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
```

Do not commit secrets. Copy [`.env.example`](.env.example) only for local use.

## Contributions

Follow [`CONTRIBUTING.md`](CONTRIBUTING.md). In particular: search/reuse before creating a
capability, retain architecture boundaries, add forward Flyway migrations for applied databases,
update source-anchored docs, and run the complete verification gate before requesting review.
