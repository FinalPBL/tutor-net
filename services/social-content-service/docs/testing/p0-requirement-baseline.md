# P0 requirement baseline

Source: workspace `Requirement/SRS-Bản nộp.docx`, reviewed 2026-11-17.
Code baseline: `06e1e8430cea2179789cfa53e81d782391710dd1`.
This document defines planned acceptance checks; it does not declare them passed.

## Approved implementation decisions

The approved plan retains Like/Unlike, public active-content reads, administrator
hide/restore, physical post deletion with cascading comments/likes, and one optional
image per post. These are implementation decisions, not additional verbatim SRS rules.
Do not invent quota, ranking weights, reaction types, appeals or automated moderation.

## Traceability and acceptance checks

| Requirement | Acceptance evidence required | Current evidence / remaining work |
|---|---|---|
| FR-13: manage own posts | Create/read/update/delete persists expected fields; another user cannot mutate; invalid input leaves no changes | Controller/use case/JDBC implemented; full API/database tests remain P1 |
| FR-13: comment and interact | Comment CRUD and Like/Unlike persist expected state; duplicate likes impossible; hidden/deleted parent handling is consistent | Implemented; negative/concurrency/API tests remain P1 |
| FR-13 and section 2.2.4: moderation | Admin hide/restore changes visibility; non-admin rejected without writes; administrative handling is observable | Hide/restore implemented; policy/discovery/audit completeness remains P1/P2 |
| FR-01, BR-01, AC-11 | Authentication, role and ownership checked by backend; rejected calls change neither business data nor outbox | JWT and use-case checks exist; full negative state assertions remain P1 |
| AC-13, C-01..C-05 | Only owned PostgreSQL tables are written; no cross-service FK; integration uses contract | Schema/ports/event contract exist; architecture and integration verification required |
| AC-14, section 2.7.3 | Rollback leaves no partial mutation/event; retry/redelivery does not introduce unintended duplicates | Transactional outbox exists; failure injection and concurrency checks remain P1 |
| FR-16, BR-11 | Post events support separate read projection; Feed does not become command authority | Event contract exists; consumer compatibility remains P1; Feed implementation is outside this service |
| C-07 | Optional image binary lives in object storage, not business tables; ownership and upload/read flow verified | Object key and presigned PUT implemented; real storage lifecycle checks remain P2 |
| Sections 2.7.5..2.7.7 | Explicit API inputs/results/errors usable consistently by Web/Mobile | API documentation and client contract verification remain P2 |
| AC-15 | Approximately 50 concurrent users; review errors/logs and data consistency | Load verification remains P3; no invented p95/p99 SLA |

## P0 technical gates

1. Run Windows wrapper `mvnw.cmd -U -B -ntp clean verify`.
2. Inspect actual Surefire/Failsafe counts; Docker-dependent skips are not PASS.
3. Build service Docker image after successful JAR packaging; inspect runtime and
   verify startup against an isolated PostgreSQL database when available.
4. Root `.github/workflows/ci.yml` already detects changed `services/<name>` paths,
   runs Maven verification, rejects missing/skipped migration tests and builds/scans
   images. Nested service workflows do not execute independently; no duplicate
   workflow is needed. GitHub execution remains unverified until an authorized push/PR.
5. Service Dockerfile referenced absent `docker/logs`. Remove that redundant COPY:
   the preceding RUN already creates `/app/logs` with runtime-user ownership.

Infrastructure deployment, commits, publishing images and pushes are not part of P0.

## Runtime defect found during P0

The initial 159-test Maven gate passed, but an isolated image startup failed:
existing platform adapters require Jackson 2 `com.fasterxml.jackson.databind.ObjectMapper`,
which Boot 4 did not supply. A service-local conditional compatibility bean now
supplies that mapper. Its regression test requires ISO-8601 Instant serialization
to preserve the published event contract. The first regression run correctly
rejected numeric timestamp serialization; the mapper explicitly disables it.
This does not migrate HTTP JSON or change business policy.

The next startup exposed a second independent blocker: `IdempotencyProperties`
has a canonical record constructor and a convenience overload. Explicit
`@ConstructorBinding` selects the canonical constructor without altering defaults.
A property-binding context test checks capability state and body-size defaults.

The following startup exposed missing `RestClient.Builder`; the service now declares
Boot's `spring-boot-starter-restclient` for its existing outbound HTTP adapter.

## P0 evidence (2026-11-17; updated 2026-11-18)

- Final Windows wrapper clean verify: BUILD SUCCESS; Spotless and coverage gate passed.
- PostgreSQL migration integration tests ran through Testcontainers, not skipped.
- Earlier Docker image builds passed and runtime ran as UID/GID 65532.
- On 2026-11-17 final image verification was blocked by Docker RPC EOF/HTTP 500
  and a full C: drive. On 2026-11-18 C: had 18.30 GB free and Docker 29.6.1 responded.
- Final image after RestClient dependency change built successfully on 2026-11-18.
  Isolated PostgreSQL 18 startup returned readiness UP; runtime UID/GID 65532:65532.
  Outbox remained enabled; Kafka was explicitly disabled for this startup smoke test.
  This is not evidence of Kafka delivery, S3Mock integration or FR-13 acceptance.
- Local P0 build/startup gates are complete. Temporary smoke-test containers and
  network were removed; no existing user data was deleted.
- GitHub CI: existing root workflow statically inspected; no remote execution or push.
- No commit, push, image publication or deployment performed.

Evidence files in service working directory: `p0-verify.log`, `p0-docker.log`,
`p0-startup.log`, and Maven `target/surefire-reports` / `target/failsafe-reports`.
Work was performed in an isolated extracted snapshot under `.worktrees/social-content-p0`;
the pre-existing checkout and its branch were not switched or overwritten.
