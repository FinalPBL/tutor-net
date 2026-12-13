# Social Content completion evidence

Requirement: workspace `Requirement/SRS-Bản nộp.docx`.
Baseline commit: `06e1e8430cea2179789cfa53e81d782391710dd1`.
Working copy: isolated `.worktrees/social-content-p0`; no commit or push authorized.

## Requirement mapping

| Requirement | Implementation and executable evidence |
|---|---|
| FR-13 posts/comments/interactions | HTTP lifecycle, comment ownership/delete, repeated desired Like state; real PostgreSQL assertions in SocialContentAcceptanceIT |
| FR-13 moderation; section 2.2.4 | Admin discovery endpoints include hidden content; hide/restore transactional audit; active-only public reads |
| FR-01, BR-01, AC-11 | Real RSA-signed JWT through configured JWKS decoder, role and owner negatives, invalid JWT; rejected requests leave database/outbox/audit unchanged |
| AC-13 ownership | Owned migrations V2/V3; logical user/audit references; only local post FK; CleanArchitectureTest; event contract remains external interface |
| AC-14 consistency | Parent-before-child row locks; concurrent edit/hide test; injected outbox insert failure rolls back post; stale claim fencing and retry retain serialized event identity |
| FR-16 / BR-11 | Post lifecycle events delivered to real Kafka; envelope/key assertions; Feed consumer implementation remains outside Social Content |
| C-07 optional image | Real presigned PUT to S3Mock through the AWS SDK S3 contract, attachment existence/type/size/ownership checks, presigned GET roundtrip; no binary database column |
| AC-15 | 50 concurrent authenticated users each create a post, read five times, comment and like; assert exactly 50 posts/comments/likes/outbox records; no invented latency SLA |
| Maintainability / client consistency | README endpoint/error/pagination contracts; shared Problem Detail and actor context; no domain cross-service imports |

## CI gates

- Migration tests require Docker and fail rather than `disabledWithoutDocker` skip.
- `scripts/verify-test-reports.py` rejects missing/empty/failed/errored/skipped suites
  across both Surefire and Failsafe; requires migration and acceptance suites.
- Four Python tests prove the report gate accepts valid reports and rejects skips,
  absent reports and missing acceptance suite.
- Root CI runs the gate for Social Content after clean verify, before image scanning.
- Feature branch pushes run CI. Feature pushes do not publish service images.
- Existing coverage threshold and assertions are retained.
- Social Content HIGH/CRITICAL scan does not ignore unfixed vulnerabilities.
- GitHub checks and branch protection cannot be certified from a local run; no push
  or repository settings change is performed by this work.

## Security remediation

Initial Trivy image scan returned 19 HIGH/CRITICAL findings (no ignores added).
The following patched lines were selected from the report's FixedVersion entries:
Tomcat 11.0.25, Jackson 2.21.7 and 3.1.7 BOMs, AWS SDK S3,
Guava 33.7.2-jre, lz4-java 1.11.4, snappy-java 1.1.10.9.
All changes remain service-local. Final scan result must be read from
`security-report.json`, not inferred from version changes.

## Scope and limits

- Like/Unlike, public active-content reads, one optional image, Admin hide/restore
  and physical deletion follow the approved plan; they are implementation decisions
  where the SRS is not explicit.
- POST Like toggle remains for existing clients; retries should use PUT/DELETE.
- No quota, ranking weights, reaction catalogue, appeals or automated moderation
  policy is invented.
- Storage metadata validation does not decode images or scan malware. Issued image
  URLs remain valid until their configured expiry even if content is later hidden.
- Objects are retained after post deletion/replacement. No destructive retention
  policy or cleanup of existing user data is applied.
- At-least-once publication is not exactly-once. Feed must deduplicate by eventId;
  consumer acceptance belongs to Feed and is not certified here.
- The 50-user test is an initial acceptance workload, not sustained production
  capacity certification or p95/p99 SLA measurement.

## Verification status

Final clean verification on 2026-11-18: BUILD SUCCESS, 171 tests, zero
failures/errors/skips (155 unit/architecture tests, six migration tests, ten
acceptance tests). Instruction coverage is 87.09%, above the unchanged 60% gate.
Four Python report-gate tests passed. Actionlint including ShellCheck passed.

The expanded 50-user workload completed 400 HTTP requests and asserted 50 posts,
50 comments, 50 likes and 50 outbox records. Full acceptance tests used real JWT
signatures/JWKS, PostgreSQL, Kafka and S3Mock, not mocked persistence or storage.

The final Docker image `tutornet-social-content:acceptance` built successfully.
An isolated image smoke test returned readiness UP and an empty public post list
from a fresh database; runtime UID/GID was 65532:65532. Kafka was disabled only in
this standalone startup smoke test; the acceptance suite enabled and used Kafka.
Temporary smoke-test containers/network were removed; existing user data was not deleted.

Final combined Trivy vulnerability/secret scan after the patches returned exit 0
with no HIGH/CRITICAL findings and no ignore/unfixed exclusions enabled.
Raw evidence: `full-verify.log`, `image-build.log`, `image-startup.log`,
`security-scan.log`, `security-report.json` and the Maven XML reports in `target/`.

No GitHub CI run has been triggered or certified. Local checks cover this service
and the edited workflow; unrelated monorepo services are not certified by this report.
Commit, push, publishing and deployment remain unauthorized and were not performed.
