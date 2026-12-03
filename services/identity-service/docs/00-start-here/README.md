# Start Here

This directory is the required entry point for every developer and coding agent working on this template.

## Required Reading Order

1. This README
2. [`template-capability-map.md`](template-capability-map.md) — every reusable capability, exact class names, config properties
3. [`do-not-reimplement.md`](do-not-reimplement.md) — look up "I need X" → find what already exists
4. [`before-you-code.md`](before-you-code.md) — decision ladder before touching the repository
5. [`code-placement-matrix.md`](code-placement-matrix.md) — where every type of code belongs
6. [`../architecture/cqrs.md`](../architecture/cqrs.md) — future-service logical/single-store CQRS convention, when applicable
7. [`../recipes/README.md`](../recipes/README.md) — focused implementation recipes
8. [`../ai-development/ai-coding-rules.md`](../ai-development/ai-coding-rules.md) — AI-assisted change controls

## Template Purpose

This is a **business-free** Spring Boot baseline for backend microservices. It provides:
- Clean Architecture / Ports and Adapters structure
- DDD-ready package layout
- Standardized reusable technical capabilities
- Architecture enforcement via ArchUnit
- CI quality gates (build, test, security)

It does **not** contain TutorNET business domain code.
It distinguishes between:
- **CORE TEMPLATE**: Universal microservice foundations (logging, exception handling, security foundation, request context, validation, configuration, observability, REST conventions). Always available and loaded.
- **OPTIONAL CAPABILITIES**: Idempotency (`platform.idempotency.enabled=true`), Outbox (`platform.messaging.outbox.enabled=true`), Inbox (`platform.messaging.inbox.enabled=true`), Client Log Ingestion (`platform.observability.client-logging.enabled=true`, disabled by default). Core database schema baseline (`db/migration/core/V1__init_core.sql`) runs by default. Idempotency (`platform_idempotency_record`), outbox (`platform_outbox_event`), and inbox (`platform_inbox_event`) database tables, Spring beans, and JPA entities are created and loaded ONLY when explicitly enabled by configuration (`db/migration/optional/*`). Do not create or use optional capability tables, beans, or JPA entities unless explicitly enabled.

## Quick Orientation

```
src/main/java/com/company/microservice/
  domain/          ← pure business concepts (currently placeholder)
  application/     ← use cases + ports
    port/in/       ← inbound contracts (commands, queries)
    port/out/      ← outbound contracts (persistence, messaging, HTTP)
    usecase/       ← orchestration
  adapter/
    in/web/        ← REST controllers
    in/messaging/  ← Kafka consumers (placeholder)
    in/websocket/  ← WebSocket (placeholder)
    out/persistence/ ← JPA adapters
    out/http/      ← outbound REST adapters (placeholder)
    out/messaging/ ← Kafka publisher adapters (placeholder)
    out/cache/     ← Redis/cache adapters (placeholder)
  platform/        ← reusable technical infrastructure
  infrastructure/  ← reserved (placeholder)
```

See [`../architecture/package-structure.md`](../architecture/package-structure.md) for full details.

## Key Policy: docs/ IS REQUIRED

The `docs/` directory is intentional and required by team policy.
Do **not** delete it. Do **not** classify it as pollution.
