# Profile Service platform conformance

Session 6 review date: **2026-11-04**\
Service: `services/profile-service`\
Branch: `feat/profile-platform-conformance`\
Golden reference: `spring-backend-microservice-template` at `b7cd32a`

This is a source-backed adoption report, not a claim that every optional platform
feature is enabled or that unavailable infrastructure was exercised. The golden
template was used as a reference and was not changed. Profile-specific security,
messaging, storage, and API behavior remains owned by Profile Service.

## A. Executive assessment and inventory

Profile Service is already structurally conformant with the platform: it uses the
shared error model, request context, ID and time providers, HTTP client, security
foundation, telemetry, Kafka envelope, and transactional outbox. Kafka and Outbox
are intentionally enabled; Cache, Inbox, REST Idempotency, and Client Log Ingestion
remain opt-in and disabled. This session closed current golden-template drift in
Jackson 3 wiring, Flyway location composition, nullable client-log metadata, and
bounded idempotency response capture. The platform `IdGenerator` is used directly
in outbound adapters and adapted to a JDK `Supplier<UUID>` at the infrastructure
boundary so the application layer stays independent of `platform`.

The following classifications are used:

- **Adopted**: wired and used by a Profile runtime path.
- **Partial**: useful foundation is present, but a required guarantee or integration
  is missing.
- **Foundation only**: reusable code is present, but Profile has no approved use case.
- **Disabled**: optional capability is explicitly off.
- **Candidate**: proposed but intentionally not implemented before its design gate.

| Capability | Platform implementation | Profile implementation | Real runtime use | Missing pieces | Proposed integration | Verification |
|---|---|---|---|---|---|---|
| CAP-01 ID generation | Injectable `IdGenerator` | Used directly by outer adapters and exposed to use cases as `Supplier<UUID>` | **Adopted** for profile, detail, certificate, and file IDs | None identified | Preserve the infrastructure adapter so application/domain do not depend on `platform` | Architecture and focused tests green |
| CAP-02 Time | Injectable UTC `Clock` | Business services receive `Clock` | **Adopted** for timestamps and expiry decisions | A few platform internals still own time directly | Keep business time injected; raise platform-only drift separately | Source inspection and existing unit tests |
| CAP-03 Request context | Filter, MDC, correlation/trace propagation | Used by API errors, HTTP calls, and event envelope factory | **Partial**: request/correlation works | Filter initializes actor before authentication, so emitted `actorId` can remain null | Add a platform post-authentication actor enrichment hook | Existing request-context tests; actor gap found by call-path inspection |
| CAP-04 RFC 9457 errors | `ProblemDetail` factory and handlers | Profile handler maps domain and integration failures | **Adopted** | Contract review remains required for any new error code | Continue using Profile mappings over the shared factory | Web/security tests |
| CAP-05 Inbound security | Deny-by-default/JWT modes, headers, actor provider | Profile JWT decoder validates algorithm, issuer, audience, subject, issued/expiry times; `AccessPolicy` applies object rules | **Adopted** | Production Identity issuer/audience lifecycle is external | Preserve Profile decoder and authorization rules | Security and API tests; production Identity not exercised |
| CAP-06 Outbound HTTP | Managed `RestClient`, timeouts, context propagation, remote error mapping | `HttpIdentityClient` uses the platform client | **Adopted** | No production Identity contract or resilience policy | Keep adapter boundary; approve CAP-07/CAP-21 only with real SLO and credential contract | Rest client tests; local Identity is WireMock |
| CAP-07 Circuit breaker | Resilience4j executor/configuration | No blanket wrapper | **Foundation only** | Failure thresholds, fallback semantics, and SLO are undefined | Consider only for Identity after operational requirements exist | Platform-focused tests only |
| CAP-08 Structured logging | Sanitized structured platform events and access logging | HTTP access logging plus service cleanup warnings; MDC owns request/trace correlation during a request | **Adopted core / partial business telemetry** | Some service warnings are free-form | Normalize only stable, operationally queried events | Real console/file Logstash encoders emitted valid JSON for technical/access events; correlation keys occurred once; no Logback errors; default runtime is stdout-only |
| CAP-09 Metrics and tracing | Micrometer, Prometheus, tracing bridge | Auto-instrumentation and actuator exposure | **Adopted core** | No measured need for custom business metrics yet | Add metrics only for an owned SLO, including future cache failures | Application configuration and platform tests |
| CAP-10 Async executor | Bounded executor with request, MDC, and security-context propagation | Retained; client-log ingestion would use it if enabled | **Foundation only** for current business paths | No approved asynchronous business command | Keep transactions and business events synchronous to the Outbox boundary | Async propagation tests and source inspection |
| CAP-11 Scheduler | Scheduled execution foundation and `JobRunner` error wrapper | Outbox publication and orphan cleanup use scheduled jobs with database coordination | **Adopted** | Production cadence, overlap, and ownership remain operational settings | Retain database fencing/locks; do not add an external scheduler without an ADR | Scheduler source inspection and Docker-backed integration tests |
| CAP-12 Kafka publication | Event publisher and error handling | Outbox publisher uses Profile topic configuration | **Adopted** | Production broker/ACL verification | Retain at-least-once semantics and observable publish failure | Publisher tests and containerized Kafka integration green; production broker not exercised |
| CAP-13 Event envelope | IDs, type/version, time, producer, trace/correlation/causation, payload | Profile events use the platform envelope | **Adopted** | Actor enrichment gap from CAP-03 | Fix centrally rather than adding a Profile-only envelope | Envelope tests and source inspection |
| CAP-14 Transactional outbox | Transactional record, lease/fencing, retry/dead state | `ProfileEventJournal` writes with business transactions | **Adopted** | Operations policy for terminal DEAD rows | Preserve mandatory non-local startup check; define alert/runbook | Unit and Docker-backed Profile API integration tests green |
| CAP-15 Inbox deduplication | Database-backed execute-once capability | Disabled; provisioning has business-key/advisory-lock idempotence | **Not selected** | No evidence that generic Inbox adds value for this consumer | Enable only for a consumer whose event-ID replay contract requires it | Property/source inspection |
| CAP-16 REST idempotency | Annotation/filter/database replay with bounded captures | Retained but disabled and no Profile operation annotated | **Disabled; runtime foundation verified** | Endpoint semantics and client retry contract | Do not enable globally; approve per operation; streaming/async endpoints are ineligible | Real MVC/Jackson replay, disconnect, size/streaming/async/accessor/failure coverage plus 23 real Tomcat error/redirect, commitment, retained-body, and claim-expiry regressions green |
| CAP-17 Cache | Caffeine/Redis conditional configuration, five-minute default Redis TTL, no null values | Configuration present; no cache annotations or runtime keys | **Candidate; disabled** | Transaction boundary, failure policy, keys, per-cache TTLs, invalidation, telemetry | Use the cache gate in section C; start with location reads only | Configuration tests only; no live Redis |
| CAP-18 Client log ingestion | Bounded/sanitized async endpoint with rate limiting | Platform copy retained; disabled by property | **Disabled** | Privacy, retention, and exposure decisions | Keep off until explicitly approved | Focused nullable-metadata regression test green |
| CAP-19 ETag / optimistic concurrency | ETag parsing and precondition errors | No controller version contract and no JPA `@Version` | **Foundation only** | API contract and persistence migration | Adopt only through an explicit API/data change | Source inspection |
| CAP-20 Startup validation | Fail-fast property validation | Adds Profile rule requiring Kafka and Outbox outside local/test | **Adopted** | None identified | Preserve service-specific checks | Existing startup/configuration tests |
| CAP-21 Outbound OAuth2 | Dependency/extension foundation | Identity adapter obtains client-credentials tokens itself | **Partial** | Shared token cache/refresh, credential rotation, production Identity contract | Prefer one platform OAuth client manager after the Identity contract is approved | Local mock coverage only |
| CAP-22 Jackson 3 / Boot 4 serialization | Tools Jackson mapper and managed REST/error serialization | All platform paths now use `tools.jackson`; legacy service mapper removed | **Adopted in this session** | None identified | Keep a single managed mapper; do not reintroduce Jackson 2 compatibility beans | New production-context regression green |
| CAP-23 Validation and merge patch | Bean validation plus error mapping | DTO validation and explicit JSON Merge Patch validation | **Adopted** | Persistence adapter still enforces a few pagination bounds | Move validation only when doing so preserves the published contract | Web/application tests |
| CAP-24 Persistence foundations | Core/property-gated Flyway locations, JPA entity isolation, and auditing foundation | Profile owns business migrations, enables Outbox only, and controls domain timestamps explicitly | **Adopted migration isolation / auditing foundation only** | No migration-composition gap; no demonstrated need for annotation-driven audit fields | Compose service and platform locations; keep current domain-owned timestamps | Location regression and 6 Docker-backed migration tests green |
| CAP-25 Kafka consumption and DLT | Listener retry/DLT infrastructure discovered beyond the canonical publisher capability | Identity provisioning consumer retries and publishes to DLT; DLT send failure is not swallowed | **Adopted** | Production topic/ACL/retention contract | Preserve current fail-loud behavior | Messaging tests and containerized Kafka integration green; production broker not exercised |
| CAP-26 OpenAPI | SpringDoc configuration and conditional exposure | Published `docs/openapi.json`; UI disabled by default | **Adopted contract artifact** | Generated-vs-published drift gate is not established | Review contract explicitly when endpoints change | Existing API suite; no contract change this session |
| CAP-27 Transactional object storage | Not a generic platform capability | Profile `TransactionalFileLifecycle` coordinates upload/rollback/orphan cleanup | **Adopted service capability** | Production AWS S3 lifecycle and alert verification | Keep service-owned; do not generalize without a second use case | Storage tests and containerized S3 integration green; production object store not exercised |
| CAP-28 Quality gates | Enforcer, Spotless, JaCoCo, ArchUnit, SBOM | Inherited and service architecture rules retained | **Adopted** | Docker is required for the full local gate | Run `clean verify` with Docker before merge | Exact full gate green; details in section F |
| CAP-29 Health and graceful operation | Actuator liveness/readiness and graceful shutdown settings | Configured; Redis health off while cache is off | **Adopted** | Deployment probe verification | Enable dependency health only when the dependency is required | Configuration/source inspection |
| CAP-30 Request/file limits | HTTP and client-log body guardrails | Avatar/certificate limits and bounded request drain | **Adopted** | Production proxy limits must match | Keep limits contract-aligned across proxy and service | Existing web/storage tests |
| CAP-31 Logical CQRS | Guidance and extension points, not a separate runtime | Separate command/query ports over one service-owned database | **Adopted as code organization** | No reason for a second store or framework | Keep one database; introduce projections only for measured needs | Architecture tests/source inspection |

## B. Changes made in this session

Classification was **REUSE** for golden hardening and **EXTEND** only where Profile
already had service-owned integration behavior. No new platform abstraction or
backend contract was introduced.

1. Replaced remaining Jackson 2 imports in platform-derived production paths and
   tests with Spring Boot 4's Jackson 3 API. Removed the legacy mapper bean from
   `ProfileTechnicalConfiguration` while retaining its clean-architecture ID adapter.
2. Preserved service-owned Flyway locations while composing core and optional
   platform migration locations.
3. Preserved legal null values in client-log metadata instead of using a map copy
   operation that rejects them.
4. Changed idempotency capture so a bounded replayable outcome is completed after
   transaction completion but before client delivery. A client disconnect can no
   longer strand a successful mutation in `IN_PROGRESS`. Exact-limit responses are
   replayable; oversized or explicitly flushed responses stream without replay and
   without unbounded buffering.
5. Injected `IdGenerator` directly into outbound adapters and retained a minimal
   infrastructure adapter to expose it as `Supplier<UUID>` to application/domain
   code. The full architecture suite proved that a direct application dependency on
   `platform` is not conformant.
6. Added narrow regressions that failed before each production change and pass after
   it, including a production-like Jackson application-context test.
7. Preserved Profile-specific safeguards: strict JWT validation, mandatory
   Kafka/Outbox outside local/test, fail-loud disabled outbox behavior, and DLT send
   failure handling.
8. Corrected normal Jackson/output-stream flush handling so bounded MVC JSON remains
   replayable. Explicit response commitment, async handling, and overflow now select
   bounded pass-through behavior; writer and output-stream access follows servlet rules.
9. Made MDC the owner of request/trace fields during request-scoped structured logging,
   while preserving explicit event correlation outside request threads. Reserved fields
   cannot be overwritten by metadata. Profile defaults to structured stdout only; file
   logging remains an explicit `LOG_FILE` opt-in.
10. Replaced order-sensitive missing-bean selection for `NoopEventJournal` with the
    property condition mutually exclusive with `ProfileEventJournal`. Disabled/default
    outbox remains fail-loud on append; enabled outbox always selects the real journal.
11. Corrected the terminal servlet lifecycle: errors and clearing redirects discard
    captured/pending writer bytes without delivering them. All Servlet 6.1 redirect
    overloads honor `clearBuffer`; retaining redirects stage only bounded bytes before
    native delegation and let the container recompute Content-Length. Terminal outcomes
    cannot be flushed or replayed by filter completion; genuine committed-response
    rejection remains native. Non-replayable claims retain the existing finite TTL policy.

## C. Cache architecture gate

### Candidate reads

| Candidate | Decision | Reason |
|---|---|---|
| Location by ID | **Phase-1 candidate** | Public, service-owned, authorization-independent reference data |
| Normalized location list pages | **Phase-1 candidate** | Read-heavy and safe when every filter/page input is part of the key |
| Public tutor projection | Defer | Multi-table value; visibility also depends on Identity and every mutation must invalidate it |
| Own profile, admin detail, internal projection, public learner | Exclude | Authorization/context sensitive; a key or invalidation error could disclose private data |
| Presigned avatar/certificate/file URLs | Exclude | Short-lived credentials must not outlive their source policy |
| Errors and absent values | Exclude | Avoid negative caching and recovery delays |

### Proposed design

- **Key model:** versioned, service-prefixed keys such as
  `profile:v1:location:id:{locationId}` and
  `profile:v1:location:list:{province}:{district}:{page}:{size}`. Inputs must be
  normalized exactly once. Values are immutable query DTOs, never JPA entities.
- **Read-through behavior:** use cache-aside at the outbound query boundary. A cache
  miss reads PostgreSQL and stores only a successful value. A Redis read error falls
  back to PostgreSQL and emits a bounded structured event and metric.
- **Write-through meaning:** PostgreSQL remains authoritative. Do not write Redis
  before commit. Register eviction after successful database commit, then let the
  next read repopulate. Prefer eviction over writing a full projection because two
  concurrent writers can otherwise publish cache values out of order.
- **TTL:** begin with the platform's five-minute default for location caches. Add
  per-cache TTLs only from measured freshness/load requirements. Do not cache nulls.
- **Consistency guarantee:** no cache change occurs for a rolled-back transaction.
  A successful database commit may briefly precede eviction or repopulation. The
  design therefore provides database authority and eventual cache convergence, not
  an atomic PostgreSQL+Redis commit and not unconditional read-your-writes across
  requests.
- **Redis failure:** reads degrade to PostgreSQL. Database writes remain successful;
  cache failures are observable and stale entries converge by retry, invalidation,
  namespace change, or TTL. A cache outage must not become a Profile outage unless a
  future SLO explicitly chooses that trade-off.
- **Concurrent updates:** retain database locking for writes, perform after-commit
  eviction, and avoid blind cache puts. If mutable Profile projections are adopted
  later, include a source version in the value and reject older replacement values.
- **Event invalidation:** existing outbox events can provide reliable, at-least-once
  invalidation for future public projections. Invalidators must be idempotent. The
  location dataset currently has no runtime mutation path; a deployment/import must
  invalidate by namespace/version or explicit cache clear.

Spring Data Redis supports a transaction-aware `RedisCacheManager`, which defers
cache operations until transaction completion. That feature does **not** create a
distributed atomic transaction between PostgreSQL and Redis; this limitation is an
architectural inference from the two independent resources. See the upstream
[Redis cache documentation](https://github.com/spring-projects/spring-data-redis/blob/main/src/main/antora/modules/ROOT/pages/redis/redis-cache.adoc).

### Smallest required platform extension

Before enabling `CACHE_ENABLED`, extend the reusable cache foundation with:

1. an explicit transaction-aware Redis cache manager;
2. a cache error policy that falls back on reads and reports read/write/eviction
   failures through structured logs and Micrometer;
3. named per-cache TTL configuration and stable serializer/key-version conventions.

This is a **platform extension proposal**, not a Profile-local workaround. A generic
multi-level cache, cache domain service, or distributed lock is not justified.
Profile-specific cache names, DTOs, and invalidation triggers remain in Profile.

### Required tests before activation

- hit, miss, key normalization, TTL, no-null, and no-error caching unit tests;
- rollback proves no cache mutation, commit proves after-commit eviction;
- Redis-down reads fall back to PostgreSQL with telemetry;
- Redis-down writes commit to PostgreSQL and converge after recovery/TTL;
- concurrent writes cannot let an older projection replace a newer one;
- authorization-sensitive and presigned responses never enter a cache;
- duplicate outbox invalidations are harmless;
- PostgreSQL+Redis integration coverage using real containers.

### Compatibility and operational risks

Serializer or key changes can strand incompatible values; unsafe keys can leak data;
failed invalidation can serve stale projections; synchronous Redis calls add latency;
and enabling Redis changes deployment, credentials, health, capacity, and incident
ownership. For these reasons runtime caching remains deliberately unimplemented in
this session pending approval of the extension and consistency policy.

## D. Platform extension register

| ID | Gap | Smallest owner/correction | Why not service-local | Status |
|---|---|---|---|---|
| PEX-01 | Request context can miss the authenticated actor | Platform post-authentication context enrichment | Every secured service/event envelope has the same ordering issue | Proposed |
| PEX-02 | Cache foundation lacks transaction/failure/telemetry policy | Extension described in section C | These are Redis/Spring cache semantics, not Profile domain behavior | Approval required before cache activation |
| PEX-03 | Outbound OAuth2 has no shared token manager | Platform OAuth2 client-credentials manager after Identity contract approval | Duplicated token caching/refresh is cross-service technical debt | Proposed; external contract blocked |
| PEX-04 | A few platform internals construct IDs/time directly | Incrementally inject platform ID/time providers where determinism matters | Avoid Profile-only forks of shared internals | Backlog; no Profile behavior change justified now |
| PEX-05 | Source docs drift on optional idempotency and event-envelope shape | Correct golden documentation | Adoption decisions depend on accurate platform contracts | Proposed documentation-only extension |

No golden-template change was made because each item needs platform-level review or
an external contract decision.

## E. Deliberate non-adoptions and remaining engineering decisions

- Cache stays off until PEX-02 and the section C guarantee are approved.
- Inbox stays off because the Identity provisioning path already has business-key
  deduplication and no event-ID replay requirement has been demonstrated.
- REST Idempotency stays off because no endpoint/client retry contract was selected.
- ETag stays foundation-only because it requires an API contract and data migration.
- Circuit breaker and shared OAuth remain pending the production Identity contract
  and SLOs; local WireMock behavior is insufficient evidence.
- Public tutor caching remains out of phase 1 until Identity-driven visibility and
  every Profile mutation have a reliable invalidation design.
- The outbox DEAD-row alert, ownership, and replay runbook remain an operational
  requirement before production.

## F. Verification ledger

| Check | Evidence/result | Interpretation |
|---|---|---|
| Baseline `mvnw clean verify` in the managed sandbox | **Blocked during clean**: sandbox identity could not delete an owner-created target file | Filesystem ACL limitation, not a source failure |
| Baseline `mvnw clean verify` as the worktree owner | Unit/architecture phase: **174 tests, 0 failures/errors/skips**. `DatabaseMigrationIT`: **6 skipped** without Docker. `ProfileApiIT`: **1 error** because Testcontainers could not find Docker. Build failed | Baseline source gates reached integration; full gate not green because Docker was unavailable |
| Focused RED suite before production edits | **27 tests, 5 failures** | Failures matched Jackson, Flyway composition, null metadata, and two oversized-response defects |
| Same focused suite after production edits | **27 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** | Regression batch is green |
| Idempotency remediation RED | **18 tests, 2 failures, 0 errors, 0 skipped** before the production fix | Proved the client-delivery ordering defect and premature replay completion after explicit flush |
| Idempotency and adjacent focused GREEN | **32 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** | Covers idempotency, capability activation, client-log ingestion, and Jackson production wiring |
| First remediation clean gate | **182 unit/architecture + 31 Docker integration tests passed; build failed only at Spotless** because the new test file had one formatting violation | The formatter-prescribed line wrapping was applied; no production behavior changed |
| Pre-remediation `.\\mvnw.cmd -B -ntp clean verify` | **BUILD SUCCESS** at **2026-11-04 02:08:52 +07:00**: Surefire **182 tests, 0 failures, 0 errors, 0 skipped**; Failsafe **31 tests, 0 failures, 0 errors, 0 skipped** | Exact service gate passed from `clean`; Testcontainers 2.0.5 connected to Docker Desktop 29.9.2, and executed `DatabaseMigrationIT` (6) plus `ProfileApiIT` (25) against real PostgreSQL/Kafka/object-storage containers. It is baseline evidence only after P0-T03R source edits |
| Formatting, coverage, packaging, SBOM | Spotless: **215 files clean**. JaCoCo: **87.44% instruction** (12,794/14,631), **88.93% line** (2,563/2,882), **68.22% branch** (863/1,265); configured 60% instruction threshold met. Boot JAR and CycloneDX 1.6 BOM with 216 components generated | All non-test verify gates passed in the same final run |
| P0-T03R runtime RED evidence | Idempotency lifecycle: **22 tests, 2 failures, 1 error** (explicit commitment, async lifecycle, repeated writer); the isolated real Spring Jackson 3 converter test then failed because `IdempotencyStore.complete(...)` was not invoked under the old output-stream flush behavior. Logging/event activation: **5 tests, 2 failures** with the exact Logback duplicate `requestId` error in both CONSOLE and FILE plus reversed-import no-op activation | Each new regression failed against the prepared merge before its production correction |
| P0-T03R idempotency GREEN | **23 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** at **2026-11-04 14:20:26 +07:00** | Includes real Spring MVC/Jackson 3 serialization/replay and an isolated real-converter flush regression, plus disconnect, size, streaming/async, accessor, and failure lifecycle coverage |
| P0-T03R logging/event GREEN | **5 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** at **2026-11-04 02:38:43 +07:00** | Real console/file JSON was parsed, required events were present, correlation keys occurred once, MDC was cleared, Logback status had no new errors, and adapter selection was import-order independent |
| P0-T03R combined focused gate | **47 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** at **2026-11-04 14:20:45 +07:00** | Re-ran idempotency, real logging, stdout default, request context/MDC, event activation, Jackson production wiring, security, and startup validation together after formatting |
| P0-T03R stdout default | Included in the combined gate above | A fresh default logging initialization has structured CONSOLE and no FILE appender, preventing duplicate Kubernetes emission and avoiding a writable-root dependency |
| P0-T03R formatting | Spotless: **218 Java files clean; BUILD SUCCESS** at **2026-11-04 14:21:14 +07:00** | No Java formatting drift after the focused remediation |
| P0-T03 FINAL before F2 | **191 Surefire + 31 Failsafe tests passed** at **2026-11-04 14:43:48 +07:00**, but integration review blocked the local merge | Real Tomcat reproduced premature HTTP 200 commitment before sendError/sendRedirect; a green build alone was insufficient |
| P0-T03F2 RED | **23 tests, 7 failures, 2 errors, 0 skipped** at **2026-11-04 15:04:14 +07:00** | Real Tomcat tests caught both sendError overloads/default redirect committing HTTP 200, and retaining redirects with Content-Length failing to deliver their bodies (bounded read timeouts) |
| P0-T03F2 focused GREEN | **56 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS** at **2026-11-04 15:05:48 +07:00** | Includes 23 new real Tomcat cases plus existing filter, real MVC/Jackson, and store regressions. Errors return 400/500 with container error bodies; redirects return 302/307 with Location; retained bodies are exactly 16,384 bytes; genuine commitment still rejects replacement |
| P0-T03F2 final `.\\mvnw.cmd -B -ntp clean verify` | **BUILD SUCCESS** at **2026-11-04 15:08:30 +07:00**: Surefire **214 tests, 0 failures, 0 errors, 0 skipped**; Failsafe **31 tests, 0 failures, 0 errors, 0 skipped** | 23 added servlet regressions explain the increase from 191. Docker Desktop 29.9.2 executed PostgreSQL 18/17, Kafka 4.1.0, and S3Mock integrations; Flyway, 10 architecture checks, security/startup tests, and required messaging safeguards passed |
| P0-T03F2 coverage/artifacts/runtime | Spotless **219 Java files clean**; JaCoCo instruction **87.81%** (13,073/14,887), line **89.22%** (2,616/2,932), branch **68.90%** (895/1,299). Boot executable JAR and CycloneDX 1.6 SBOM (**216 components**) generated | 60% instruction gate met. All 3,024 structured JSON records parsed; zero malformed/duplicate correlation records, appender failures, or unexpected startup failures. ERROR records were traced to expected negative tests. Focused review found no remaining blocking Profile finding |
| Security dependency remediation `.\mvnw.cmd -B -ntp clean verify` | **BUILD SUCCESS, exit 0**, **2026-11-04 16:24:51–16:28:01 +07:00**, Microsoft OpenJDK **21.0.12**: Surefire **214**, Failsafe **31**, zero failures/errors/skips | Actual XML confirms 40 unit/architecture suites and 2 Docker suites: 6 Flyway migration + 25 Profile API tests on PostgreSQL 18/17, Kafka 4.1.0 and S3Mock using Docker Desktop 29.9.2 |
| Security dependency artifacts/runtime | Spotless **219 files clean**; unchanged JaCoCo instruction **87.81%**, line **89.22%**, branch **68.90%**; rebuilt executable JAR and CycloneDX 1.6 SBOM (**216 components**) contain the three corrected versions below | **3,047** JSON records parsed with no malformed/duplicate fields; ERROR records match deliberate DLT, API error, Identity timeout and transient-database tests. Native Java 21 compression and both Snappy malformed-length probes passed; no unexpected startup/appender failures |

The older successful Docker/Postman run in `verification.md` and earlier ledger rows remain
historical evidence. The security dependency remediation gate above is the current
source-verification result. Captured logs and compatibility probes are ignored local
evidence, not generated artifacts to commit.

### Security dependency remediation

The effective Maven model did not manage these exact transitive coordinates. Three
documented `dependencyManagement` entries select the published patches without
changing Spring Boot 4.1.1, Spring Kafka 4.1.1, Kafka Clients 4.2.1 or the historical MinIO 8.6.0 dependency.

| Resolved coordinate | Before | After | Advisory / affected range |
|---|---|---|---|
| `at.yawk.lz4:lz4-java` | 1.10.1 | **1.11.4** | CVE-2026-106451 / [GHSA-mcr4-qmvw-px4g](https://github.com/advisories/GHSA-mcr4-qmvw-px4g), affected through 1.11.3 |
| `com.google.guava:guava` | 33.4.8-jre | **33.7.2-jre** | CVE-2026-102554 / [GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94), affected 4.0 through 33.7.1 |
| `org.xerial.snappy:snappy-java` | 1.1.10.7 | **1.1.10.9** | CVE-2026-108106 / [GHSA-q233-g92q-qxp6](https://github.com/advisories/GHSA-q233-g92q-qxp6) and CVE-2026-93451 / [GHSA-gwq9-9ffj-mvrv](https://github.com/advisories/GHSA-gwq9-9ffj-mvrv), affected through 1.1.10.8 |

Historical dependency-tree output confirms mediation on the Kafka and MinIO paths. The
executable JAR and generated SBOM both pass the corrected-version/old-version-absence
check, which failed for these three libraries before remediation. Published patch
artifacts and all four original advisories were rechecked. The JAR SHA-256 is
`108C91E26BAEDE3A42382CF89FC093A43800F02438E58C5EC6A7D1D134DFC62D`.

These are patched-version and runtime-compatibility results, not an overall security
closure. A separate repository CI/security change must repair the Trivy installer
download path, enforce SBOM vulnerability failures, manually extract Profile under
CodeQL, enable result reporting and resolve GitHub Code Security/settings limits.
No suppression, root workflow change, cache activation or shared environment
credential access is part of this correction.

## G. Git delivery status

- Worktree: `D:\tutor-net-profile-platform-conformance`
- Branch: `feat/profile-platform-conformance`
- Integration parents: Profile checkpoint `6c50b3005f9e9369a1866554eaf10de270176292`
  and frozen `origin/dev` `9cea8e346f2a0b908351d7c4541581f180f6fcc8`.
- P0-T04 published the verified merge `fbc43c77cde18cc0a2b65a811ddfdc554e6ef7ca`
  and opened [PR #40](https://github.com/FinalPBL/tutor-net/pull/40) targeting `dev`.
  The focused dependency follow-up uses the same feature branch; its exact delivered
  SHA and available GitHub checks are recorded in the delivery report.
- Prospective PR including dependency remediation: **48 Profile-only paths**. Three obsolete Flux files are absent from
  the result and PR delta, matching the deliberate Argo CD migration in `origin/dev`.
- PR #40 remains unmerged; shared security-pipeline gaps and deployment blockers
  remain separate from the successful local dependency verification.
- The dirty primary workspace `D:\tutor-net` was not cleaned or modified by this
  session.

## H. Kubernetes release blocker register

These deployment items are separate from Profile runtime conformance. No infrastructure
correction is authorized by P0-T03R, and the service must not be called deployable until they
are resolved and verified in a scoped GitOps task.

| Blocker | Current evidence/status |
|---|---|
| Argo root does not include the Profile workload | **Open** — the active Argo root composition must include Profile before rollout |
| Deterministic image SHA substitution is missing | **Open** — deploy by immutable digest/SHA, not an ambiguous mutable tag |
| Kafka and AWS S3 egress permissions are missing | **Open** — current NetworkPolicy does not prove required broker/object-store connectivity |
| Read-only root filesystem conflicts with file logging | **Infrastructure verification open** — Profile now defaults to stdout-only and creates no FILE appender, but the deployment must keep `LOG_FILE` unset (or mount an explicitly writable path) |
| Kubernetes requires structured JSON on stdout/stderr | **Service behavior verified; platform integration open** — Logstash JSON console output is green, but collection/routing in the active cluster is not verified |

## I. Remaining decisions

1. Approve or reject PEX-02 and the location-only phase-1 cache guarantee before any
   cache behavior is implemented.
2. Supply the production Identity API/OAuth contract and SLO so CAP-07 and CAP-21 can
   be decided from real requirements.
3. Define outbox DEAD-row monitoring and replay ownership.
4. Decide whether the platform should fix actor enrichment (PEX-01) before relying on
   event-envelope actor attribution.
5. Complete the separately scoped repository CI/security remediation and inspect
   actual image, dependency and Profile SAST results before recommending merge.
