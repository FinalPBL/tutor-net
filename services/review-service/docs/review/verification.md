# Verification — 2026-11-25

Branch: `feat/review-reputation-service`, based on main `997a9de0`.

Executed from the service directory:

```bash
sh ./mvnw -B -ntp spotless:apply
sh ./mvnw -U -B -ntp clean verify
```

Result: **BUILD SUCCESS**, 48.866 seconds.

| Gate | Result |
|---|---|
| Unit/architecture tests (Surefire) | 145 passed, 0 failed/errors/skipped |
| Integration tests (Failsafe) | 18 passed, 0 failed/errors/skipped |
| PostgreSQL | PostgreSQL 18 Testcontainers ran successfully |
| Spotless | 139 Java files clean |
| JaCoCo instructions | 86.63%; unchanged 60% minimum passed |
| Packaging | Executable service JAR generated |
| CycloneDX | SBOM generated; tool emitted schema-keyword warnings, build passed |

Evidence after rerunning: `target/surefire-reports`, `target/failsafe-reports`,
`target/site/jacoco/index.html`. Generated files are ignored by Git.

Verified business scenarios: one review per relationship, concurrent duplicates,
concurrent distinct relationships for the same tutor, atomic review/summary/outbox,
rollback on outbox insert failure, exact-rating HALF_UP average, HIDDEN redaction,
moderation without changing reputation, invalid rating/self-review DB constraints.

HTTP integration tests exercised the running application with signed JWTs and a local
JWKS endpoint: anonymous access, wrong issuer/audience, expired token, learner ownership,
Admin-only moderation, duplicate create, invalid rating/pagination, unsupported DELETE.
A separate test verifies DENY_ALL still blocks business endpoints.

Dependency adapter tests made actual HTTP requests to a local stand-in for the **proposed**
Scheduling shape, including upstream 503 and invalid JSON. Database tests substitute
eligibility and actor ports to isolate transaction behavior; JWT HTTP tests substitute
only the eligibility owner, while authentication and authorization execute for real.

Not verified: real Identity issuer/role claim interoperability, actual Scheduling endpoint,
Kafka broker delivery, live Search/Notification consumers, production deployment.
Outbox persistence is verified; no claim of live downstream delivery or exactly-once behavior.
See [integration requirements](integration.md).
