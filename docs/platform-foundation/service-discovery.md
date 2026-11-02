# TutorNET Service Repository Discovery

## Evidence and limits

This is a read-only discovery snapshot. Local workspace inspection found only `services/profile-service/` instantiated. The configured local remote is `FinalPBL/tutor-net`; local `HEAD` is `ce80d975bd7cc84dd6fa68cd40854ccf5f017799`. GitHub's `dev` branch was observed at `9cea8e346f2a0b908351d7c4541581f180f6fcc8`; this remote snapshot is not the local checkout revision.

GitHub repository search found `FinalPBL/tutor-net` and `FinalPBL/Profile-Service`. The latter's `main` was observed at `5b6e8f6dfb653ffdd30689c002bb53a1e445fb1b`; it also has a monorepo-shaped tree. Its profile-service README has the same blob as the monorepo's service README at the observed `dev` revision. Treat it as a duplicate/mirror candidate, not as evidence of a separate service or authoritative standalone service repository. Repository ownership/fork relationships and current maintenance status were not established.

The remote `services/profile-service/README.md` describes a Java 21 / Spring Boot 4.1.1 service using MVC/Security, JPA/Flyway, PostgreSQL, Kafka, WireMock and MinIO. It says local Identity is WireMock, cross-service contracts are not production integrations, and Kafka/outbox are enabled while Inbox/cache/REST idempotency are disabled in that service. These are README claims, not a fresh service build or runtime verification in this discovery task.

The referenced Google Drive SRS and architecture/test documents could not be read as document text in this session. Treat requirements derived from them as unresolved until the source documents are made accessible.

## Service inventory and analysis order

The local [services README](../../services/README.md) is authoritative for the planned 13 service names and instantiation state. Analyze the existing `profile-service` first, then resolve the canonical repository/source for each not-yet-instantiated service before planning implementation. Suggested follow-up order:

1. **Profile Service** — existing local and monorepo implementation; reconcile the duplicate/mirror candidate and verify current runtime/test evidence.
2. **Identity Service** — validate the actual repository and contract used by Profile; the local Profile README explicitly says its Identity is mocked.
3. **Search Service** — verify the service repository and its relationship to Profile projections/events before describing integration.
4. **Remaining planned services** — use the names and dependencies in [services/README.md](../../services/README.md); inspect source and contracts before assigning a sequence. Do not infer repository existence from a service name in the plan.

This is an investigation order, not an implementation plan. Do not instantiate services, modify business code, create infrastructure, or enable platform capabilities as part of this discovery.

## Handoff questions

- Confirm which GitHub repository is authoritative for Profile Service and whether `FinalPBL/Profile-Service` is intentionally a mirror.
- Make the SRS and architecture/test references available as readable files or text.
- For each planned service, establish a canonical repository, default branch, latest commit, build/test gate, API/event contracts, persistence owner, security mode, integrations, and documentation status before proposing platform adoption.
- Keep evidence labels explicit: source-verified, test-verified, repository metadata, README assertion, proposed, or unresolved.
