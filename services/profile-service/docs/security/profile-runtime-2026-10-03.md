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

## CI configuration correction - 2026-10-05

PR #14 run `37325566814` verified the Maven build and image build successfully,
but both image scan steps stopped before scanning: Trivy Action v0.36.0 rejects
`trivyignores: /dev/null` because its entrypoint requires a regular file. The CLI
accepting `/dev/null` locally did not validate the Action's input handling. The
missing JSON artifact errors were downstream effects of this pre-scan failure.

Both jobs now create a zero-byte `.trivyignore-ci-empty` at the repository root
and explicitly pass that file to the Action. The preparation step overrides the
service job's default working directory. No CVE exclusions are added and the
HIGH/CRITICAL gate, exit code 1 and inclusion of unfixed findings are unchanged.

Actual local verification of this workflow-only correction:

- actionlint 1.7.7 passed for ci.yml and security.yml.
- The downloaded upstream v0.36.0 entrypoint reproduced the `/dev/null` failure.
- Using the new empty file reached a scanner test double, created JSON, ignored
  no entries even with a populated default `.trivyignore`, and preserved scanner
  exit codes 0 and 1. This verifies Action wiring, not a vulnerability scan.
- Application source/runtime is unchanged; the existing CI Maven build passed.
  Full Maven was not repeated locally for this workflow-only correction.

Raw logs/probes are in ignored `.local/ci-pr14-7668295/` and
`.local/trivy-action-regression/`. A new GitHub CI run is needed to establish the
actual scanner result. No MinIO vulnerability is claimed fixed by this change.

## MinIO gate aligned with dev - 2026-10-05

Following the user's request to keep DevOps' approach, only the MinIO blocking
gate now uses `ignore-unfixed: true`, matching the current `origin/dev` workflow
at `870c85c`. The MinIO source/image/manifests are unchanged; Profile still uses
`ignore-unfixed: false`. The regular empty ignore file fix remains in place.

To avoid hiding the residual risk, MinIO runs two scans:

- `Report all MinIO vulnerabilities`: unfiltered HIGH/CRITICAL report, scanner
  exit code 0 for findings. Scanner/runtime errors still fail the step.
- `Scan MinIO image with Trivy`: blocking HIGH/CRITICAL gate, exit code 1 for
  findings with fixes, excluding unfixed findings as dev currently does.

Both `trivy-image.json` (unfiltered) and `trivy-gate.json` (filtered gate) are
uploaded in the MinIO artifact. The previous 2 CRITICAL/4 HIGH findings have no
FixedVersion and may no longer block the gate. They are not patched or resolved;
this policy alignment is not approval to deploy vulnerable production storage.
No blanket CVE entries, source changes or server operations are introduced.

A green result under this policy must be reported as a policy-gate PASS, not as
zero HIGH/CRITICAL in MinIO. The earlier unfiltered gate behavior described above
is historical; the unfiltered findings remain visible in the new report step.
