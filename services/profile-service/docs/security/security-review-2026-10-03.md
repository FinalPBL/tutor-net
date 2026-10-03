# Security remediation follow-up ? 03/10/2026

Classification: EXTEND existing CI/storage integration; no API/schema migration.
Rebased fix/profile-jackson-cve onto origin/dev 6d192cc. Existing Jackson and MinIO
SDK fixes from dev retained; Tomcat 11.0.26 and runtime digest pin retained.

## Changes

- Removed blanket CVE exclusions. Image gates include unfixed HIGH/CRITICAL,
  use exit-code 1 and archive JSON via always(). SBOM gate now also returns exit 1,
  has no ignore/unfixed filter, and archives its report. Security push includes dev.
- Profile no longer creates buckets on uploads or cleanup. Default bucket is
  profile-assets, matching the shared bootstrap policy. No CreateBucket grant added.
- Local Compose builds dev's MinIO Dockerfile, bootstraps private bucket and a
  least-privilege service user before app start. Existing data volumes retained.
- MinIO image or bootstrap policy changes now also trigger the Profile integration job.
- Profile integration suite now runs real MinIO, not adobe/s3mock:latest.
  It provisions the same policy from the shared bootstrap ConfigMap and validates
  private access, presigned download, delete, forbidden bucket creation and wrong
  bucket failure, in addition to existing ownership/rollback/cleanup tests.
- Bootstrap reapplies policy, enforces private bucket, and runs nonroot without
  extra capabilities. Server/client production image references remain unchanged
  following the user's decision: MinIO is for local, DevOps chooses production
  storage. No image switch or deployment performed. Existing production MinIO/mc
  images are NOT approved as clean by this change.

## Findings at the initial review - not waived

Trivy 0.74.0 scan without ignore file and without ignore-unfixed:

| Image | Findings |
| --- | --- |
| Profile final image built from verified JAR | JAR: 0 HIGH/CRITICAL; OS: 8 HIGH |
| Old MinIO September 2025 image | 121 finding instances, 71 distinct CVEs |
| MinIO built from current dev Dockerfile | 6 instances: 2 CRITICAL, 4 HIGH |

The remaining MinIO findings are CVE-2026-33322, CVE-2026-33419,
CVE-2026-34204, CVE-2026-39414, CVE-2026-40344 and CVE-2026-41145.
Scanner has no FixedVersion for this OSS module. Upstream authentication
advisories identify patched releases in AIStor, not a drop-in newer OSS tag:
[OIDC advisory](https://github.com/minio/minio/security/advisories/GHSA-5cx5-wh4m-82fh),
[LDAP advisory](https://github.com/minio/minio/security/advisories/GHSA-jv87-32hw-hh99).
Scanner severity and actual exploit prerequisites differ: findings are not a pentest
proof, but they must not be silently filtered from release decisions.

Profile OS findings remain in expat/libuuid. Debian 12 runtime was also tested as
an alternative and rejected because it added findings; Debian 13 pin was retained at that review. The subsequent runtime change is
documented in [runtime verification](profile-runtime-2026-10-03.md).
CVE-2026-76957 remains detected; removing its ignore does not patch the library.

Do not deploy these changes as a 'clean security scan' release. Strict gates are
expected to fail until remaining findings are patched or the team approves a
separate scoped risk decision. No new risk exception has been created here.
GHCR pull returned unauthorized locally; build used the same dev Dockerfile instead.
Production storage choice, image pull access/secret and live deployment require DevOps verification.

## Reproduce locally

From services/profile-service:

```powershell
docker build -f ../../infrastructure/images/minio/Dockerfile -t tutor-net/minio:security-review ../../infrastructure/images/minio
.\mvnw.cmd -B -ntp clean verify
```

For strict scan, use Trivy with --ignorefile /dev/null, --scanners vuln,
--severity HIGH,CRITICAL and --exit-code 1; do not add --ignore-unfixed.
Raw scan JSON and build/test logs are kept in ignored .local, not committed.

## Verification

Actual local runs:

- `spotless:apply clean verify`: BUILD SUCCESS, 4m29s; 162 unit/architecture and
  32 integration tests, 0 failures/errors/skips. PostgreSQL, Kafka and real MinIO
  containers executed. Coverage and formatting checks passed.
- MinIO Docker build and final Profile Docker build succeeded.
- actionlint 1.7.7: both changed workflows passed (shellcheck included).
- YAML parsed; local Compose config validated.
- Isolated local bootstrap succeeded, including replay (exit code 0). No existing
  local stack or data volume was changed.
- Final Profile strict Trivy gate: exit 1, 8 OS HIGH, JAR 0 HIGH/CRITICAL.
- Final MinIO strict Trivy gate: exit 1, 2 CRITICAL/4 HIGH. This expected failure
  proves unresolved findings block release; it is NOT a security PASS.
- Git branch is 1 ahead / 0 behind fetched origin/dev after local rebase. Remote
  branch and PR have not been updated; GitHub CI not rerun in this change.
- No cluster deployment or production E2E executed.

Remaining decision: keep MinIO for local per user; DevOps selects patched production
storage. Bootstrap manifest image references remain unchanged pending that decision.

## Subsequent runtime work and rebase

The initial results above are historical. The branch has since been rebased onto
dev `870c85c` (2 local commits ahead at the start of the runtime work). Dev now
uses a GHCR MinIO image and `ghcr-pull` in the server/bootstrap manifests; the
rebase preserves those references. No production deployment was performed.

The current Profile Dockerfile replaces the Debian runtime with a pinned Temurin
Java 21 Alpine runtime. See [runtime verification](profile-runtime-2026-10-03.md)
for current test/scan results. The MinIO storage decision and unresolved findings
are unchanged; a Profile scan PASS must not be presented as a full CI PASS.
