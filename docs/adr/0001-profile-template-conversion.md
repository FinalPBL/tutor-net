# ADR 0001: Profile Service adopts the TutorNET platform

Status: accepted; local acceptance passed on 2026-09-22. External service contracts remain proposals.

The user requested conversion of profile-service-v2 to the TutorNET structure, a new database, JPA persistence and template contracts. The original service and its data remain untouched. The generated service lives at services/profile-service.

## Decisions

- Use the generated domain/application/adapter/platform structure and retain architecture and coverage gates.
- Use JPA for writes; use EntityManager native SELECT projections for reads. Preserve business aggregate rules and profile-before-certificate locking.
- Create a separate profile_template database and Compose volumes. Flyway manages nine business tables, platform_outbox_event and flyway_schema_history. This is deliberately not the old ten-table database.
- Enable Kafka and transactional outbox for product integration. Leave Inbox, cache and HTTP idempotency disabled.
- Adopt platform ProblemDetail (application/problem+json) and EventEnvelope. This is a breaking wire change from v2: error message becomes detail; event data becomes payload; producer is required on provision events. Existing v2 clients/events must not be sent unchanged.
- Keep Identity local mock and proposed integration contracts until the team agrees to a real Identity contract. JWT validates issuer, audience, signature and lifetime; roles still come from Identity.
- Keep DENY_ALL as baseline. The explicitly selected local/test configuration uses JWT for product API behavior.

## Consequences

The new service must pass its own tests. Existing v2 results cannot be reused. No automatic data migration, gateway deployment or real Search integration is implied. Platform outbox retries can eventually reach DEAD, requiring operator intervention. Delivery is at least once, not exactly once.

Implementation details: [conversion](https://github.com/FinalPBL/tutor-net/blob/96120a6/services/profile-service/docs/profile/conversion.md). Verification: [results](https://github.com/FinalPBL/tutor-net/blob/96120a6/services/profile-service/docs/profile/verification.md).

Profile implementation is excluded from `feat/identity-service`; the links above reference its historical snapshot before removal.
