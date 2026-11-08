# MinIO image security prerequisite for OPS2 PR #45

This custom image builds the existing source releases, with patched Go
dependencies. It does not authorize a VM3 deployment, server upgrade, data
migration or storage-format change.

| Input | Retained release / security pin |
|---|---|
| MinIO server source | `RELEASE.2025-10-15T17-29-55Z` |
| mc client source | `RELEASE.2025-08-13T08-35-41Z` |
| Go builder | `1.26.10-alpine`, immutable digest in Dockerfile |
| Runtime | Existing Alpine `3.22` line, immutable digest in Dockerfile |
| go-jose/v4 | `v4.1.6` in server; checked if linked into either executable |
| klauspost/compress | `v1.18.7` in both build stages |
| golang.org/x/net | `v0.62.0` in both build stages |
| Required x/net alignment | `x/crypto v0.58.0`, `x/text v0.43.0` in both stages |

The published x/net v0.62.0 module manifest requires those crypto/text versions
and Go 1.26.0. The first build rejected the old explicit crypto/text constraints;
they were aligned to that declared graph, without changing either source release.

The supplied CI evidence is TutorNET CI run `42326532366`, job `128263049313`:
image build and both version checks passed, but Trivy reported mc **7 HIGH** and
minio **8 HIGH**, with **0 CRITICAL** and **0 OS findings** under its policy.
The Dockerfile still selected Go 1.26.8 and stale module versions. Changing CI
path detection would conceal that supply-chain failure rather than remediate it.
The existing `fix/minio-security-build` remote branch has the same Dockerfile
as current dev; it does not include these newly required patches.

## Build and dependency guard

From the repository root:

```sh
docker build --progress plain -t tutor-net/minio:security-remediation infrastructure/images/minio
docker run --rm --entrypoint minio tutor-net/minio:security-remediation --version
docker run --rm --entrypoint mc tutor-net/minio:security-remediation --version
```

The builder runs five regression tests, then `verify.go` reads **both compiled
executables** with Go's `debug/buildinfo`. It checks toolchain/module security
floors, expected main-module identity, required linked dependencies and effective
replacement versions. An unpatched replacement cannot hide behind a patched
declared version. mc does not require an unused go-jose dependency, but any
linked copy must meet the same floor. `go version -m` also prints the embedded
graph into the build log. This guard supplements the current Trivy database;
future toolchain/module updates still require vulnerability scanning.

The negative fixtures reproduce the reported old versions. Their tests were
observed failing before guard implementation and passing after implementation.
The verifier and tests are builder-only; they are not copied into the runtime.

## Required image and compatibility validation

Keep the CI policy: HIGH/CRITICAL, ignore-unfixed and exit-code 1. Do not add
ignore entries, disable scanning or use continue-on-error. Example equivalent
local invocation:

```sh
trivy image --image-src docker --offline-scan --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --exit-code 1 --format json --output image-scan.json tutor-net/minio:security-remediation
```

If the engine transport times out, use `docker save --output image.tar` and
`trivy image --input image.tar` with the same vulnerability policy. Record the
transport separately. Require actual scan targets for **both** `/usr/local/bin/mc`
and `/usr/local/bin/minio`; an absent binary target is not a clean result.
Inspect resolved package/toolchain versions, not only vulnerability totals.

Use a disposable local container with randomly generated test credentials and
volatile `/data`. Verify liveness, then use this image's mc to authenticate,
create a test bucket, upload/read and compare a known payload, and remove that
test object/bucket. Confirm non-root execution. Keep credentials, binaries,
image archives and scan/build logs outside the Git source tree. Existing CI's
two `--version` checks remain required. This local smoke is separate from
owner-approved VM3 runtime, TLS, backup/restore and full deployment acceptance.

## Local verification — 2026-11-07

| Check | Result |
|---|---|
| Image build | PASS; actual server and client compile against the aligned graph |
| Guard regression tests | PASS, 5 tests; vulnerable toolchain/module/replacement and missing-identity fixtures rejected |
| Server CLI | `DEVELOPMENT.2025-10-15T17-29-55Z`, source commit `9e49d5e7a648f00e26f2246f4dc28e6b07f8c84a`, Go 1.26.10 |
| Client CLI | `DEVELOPMENT.2025-08-13T08-35-41Z`, source commit `7394ce0dd2a80935aded936b09fa12cbb3cb8096`, Go 1.26.10 |
| Source identity | Both CLI commits match the retained upstream release tags; mc's annotated tag was checked through its peeled commit |
| S3 compatibility smoke | PASS; readiness 200, authenticated bucket creation, upload/readback comparison, stat and removal with the paired mc |
| Runtime constraints | PASS; user 1000:1000, read-only root, dropped capabilities, volatile data and temporary credentials; container removed |
| Trivy image | PASS; detected Alpine 3.22.8 and both actual Go binary targets; OS 0, mc 0, minio 0 fixable HIGH/CRITICAL findings |
| Linked dependencies | Scanner and embedded build info confirm the table above; crypto/text resolve to 0.58.0/0.43.0 in both binaries; mc has no linked go-jose copy |
| Secret / Dockerfile configuration scans | PASS; zero source secrets and zero HIGH/CRITICAL configuration findings |
| Scope / whitespace | PASS; four files in this directory only, no CI policy or unrelated source changes |

The CLI uses `DEVELOPMENT` for these patched source builds while retaining the
original source dates and commits. No official upstream binary identity is
claimed. Local image ID:
`sha256:39e784e8ff073a311ac6abcd14a28b7b8618e1ba3f195aa13586366cbbc3f6e1`.
The direct Docker-engine Trivy scan completed; no archive fallback was needed.
Before counts above come from the supplied CI report, not a redundant local
rebuild of the vulnerable image. Production/VMware compatibility remains a
separately authorized deployment gate.

## Delivery boundary

Only this image directory is in the security change. `.github/workflows/ci.yml`,
`.trivyignore`, OPS2 Gateway/PR #45 and H3/OPS3 implementation remain unchanged.
Create a separate Draft security PR targeting dev after local gates pass.
Owner approval is required to merge it. After that merge, safely merge updated
dev into the published OPS2 branch without force pushing and rerun required
checks on PR #45. Do not deploy either change as part of this source repair.

References: [Go security release history](https://go.dev/doc/devel/release),
[Go module version selection](https://go.dev/ref/mod#minimal-version-selection),
[Go embedded build information](https://pkg.go.dev/debug/buildinfo).
