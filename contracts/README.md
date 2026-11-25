# contracts/

This directory owns **shared API contracts** between TutorNET services — REST API
specifications and integration event schemas.

---

## What Lives Here

```
contracts/
├── openapi/     ← REST service contracts (OpenAPI/Swagger)
└── events/      ← Integration event schemas and versioning
```

---

## What `contracts/` Is

| ✅ IS | ❌ IS NOT |
|---|---|
| REST API contract documents | A shared domain model |
| Published OpenAPI specifications | A shared JPA entity library |
| Integration event schema definitions | A shared business library |
| Cross-service interface contracts | Permission for cross-service database coupling |
| Event versioning information | A runtime dependency JAR |

---

## contracts/openapi/

REST service contracts where **contract-first** or **published API contracts** are useful.

Use cases:
- Publishing the OpenAPI spec for a service so downstream consumers can generate clients
- Contract-first API design documented before implementation begins
- Version-controlled API contract history

Services publish their contracts here when a stable, versionable interface exists.
Do not populate this directory speculatively.

## contracts/events/

Integration event **schemas and versioning contracts** for events published across service
boundaries via Kafka or other messaging infrastructure.

Use cases:
- Documenting the shape of events published by one service and consumed by others
- Version management for breaking event schema changes
- Source-of-truth for event field semantics across bounded contexts

---

## Governance Rules

1. **No business logic here.** Contracts describe interfaces, not implementations.
2. **No shared code JAR.** Contracts are documents (YAML/JSON/Avro/Markdown), not libraries.
3. **No cross-service database coupling.** Services share contracts, not databases.
4. **Versioning is mandatory** for published events that have consumers.
5. **Contract changes require ADR.** Breaking changes must be documented in `docs/adr/`.

---

## Current State

The Identity → Profile provisioning contract is documented in
[`events/identity-service/README.md`](events/identity-service/README.md). Other service contracts
remain to be added when their producers and consumers are approved.
