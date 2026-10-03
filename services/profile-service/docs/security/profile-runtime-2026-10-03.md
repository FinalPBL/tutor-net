# Profile runtime security verification - 2026-10-03

## Scope and result

Performed in `tutor-net-profile-security`, branch `fix/profile-jackson-cve`, after
rebasing onto dev `870c85c`. This follow-up addresses the Profile runtime and runs
the full local test suite. It does not change MinIO or select production storage.

The final Profile image passed the strict Trivy gate: **0 HIGH, 0 CRITICAL** in
both OS packages and Java dependencies; scanner exit code 0. This is a scan of
the packaged application image, not just its base. It is not a guarantee of no
vulnerabilities at other severities, unknown vulnerabilities or production
configuration issues, and is not a result from GitHub Actions.

## Runtime change

The old pinned Debian 13 distroless runtime had 8 HIGH findings in expat/libuuid.
Instead of ignoring them, the Dockerfile now uses:

```text
eclipse-temurin:21-jre-alpine@sha256:51ab5e3302e7141ce665ca3ea85e8b5cd648eafbc3c0c90dd79d6537684e4555
```

The tested image contains Temurin 21.0.12.1+1 on Alpine 3.24.2. The manifest digest
is pinned; updating the tag alone does not update this Dockerfile. Runtime remains
non-root (UID/GID 65532); files belong to that user and Java runs in headless mode.
The application JAR, API, schema and business behavior are unchanged by this switch.

Alpine uses musl and this image includes a shell, unlike the previous distroless
runtime. Packaged-image compatibility tests were added rather than assuming that
successful tests on the developer's JVM establish Linux runtime compatibility.
Verification used Linux amd64 Docker locally; other deployment architectures were
not executed. Future digest updates require the same tests and an unfiltered scan.

Official image maintenance information: [Adoptium containers](https://github.com/adoptium/containers).

## Actual verification

| Check | Actual result |
| --- | --- |
| Baseline after rebase, before runtime tests | Maven clean verify: BUILD SUCCESS |
| Full final suite: spotless:apply clean verify | BUILD SUCCESS, 12:22 min |
| Unit/application/architecture tests | 162; 0 failure/error/skipped |
| Integration tests | 34; 0 failure/error/skipped |
| JaCoCo and formatting | Passed |
| Packaged PNG/JPEG/PDF validation | Passed inside the new Java image, non-root |
| Packaged app with real PostgreSQL/Kafka | Started; health 200, unauthenticated /me 401, UID 65532 |
| Profile final Docker build | Passed |
| Final Profile Trivy 0.74.0 gate | Exit 0; OS 0 HIGH/CRITICAL; Java 0 HIGH/CRITICAL |
| actionlint 1.7.7, ci.yml and security.yml | Exit 0 |
| git diff --check | Exit 0 |

The runtime startup test is a packaging smoke test. Identity/storage endpoints
are placeholders in that test; it does not claim real Identity integration.
The existing ProfileApiIT suite separately exercised HTTP operations, mock
Identity, Kafka, PostgreSQL and real MinIO.

New tests:

- `src/test/java/com/tutornet/profile/integration/RuntimeImageIT.java` builds the
  actual service Dockerfile and tests startup plus runtime file compatibility.
- `src/test/java/com/tutornet/profile/support/RuntimeFileProbe.java` calls the
  production file validator with generated PNG, JPEG and PDF inside the image.

## Scan evidence and reproduction

Final local image: `tutor-net/profile-service:runtime-security`.

```text
sha256:3a568e652c157eb2461d58b83192747582990cc08f13c8cd508e61e6ad59d8e7
```

From `services/profile-service`, with Docker running and the existing local
MinIO test image built:

```powershell
.\mvnw.cmd -B -ntp clean verify
docker build -t tutor-net/profile-service:runtime-security .
docker run --rm -e GOMAXPROCS=2 -v /var/run/docker.sock:/var/run/docker.sock -v profile-security-trivy-cache:/root/.cache/ aquasec/trivy:0.74.0 image --parallel 1 --timeout 15m --ignorefile /dev/null --scanners vuln --severity HIGH,CRITICAL --exit-code 1 --format json tutor-net/profile-service:runtime-security
```

No ignore file entries and no `--ignore-unfixed` were used. CI's service image
scan now pins the same Trivy version; severity, exit code and no-ignore policy
remain strict. Raw evidence is local/ignored:

- `.local/verify-runtime-review.log`: rebased baseline run.
- `.local/verify-runtime-image.log`: full final Maven run.
- `.local/temurin-runtime-scan.json`: base candidate scan.
- `.local/profile-runtime-build.log`: final application image build.
- `.local/profile-runtime-final-scan.json` and `.log`: full image scan.
- `target/surefire-reports/` and `target/failsafe-reports/`: test results.

## Outstanding storage/release issue

The previous unfiltered MinIO image scan still reports 2 CRITICAL and 4 HIGH;
this task has not changed or rescanned that image. Keep MinIO for local use per
the user's decision; DevOps must select production storage. The rebase preserves
dev's GHCR MinIO manifest references. No cluster operation or deployment occurred.

A Profile image PASS does not mean all repository CI jobs pass. The separate
strict MinIO gate continues to block on those unresolved findings. No risk
exception, ignore entry or security-gate bypass was added. Postman and production
E2E were not rerun in this runtime task.
