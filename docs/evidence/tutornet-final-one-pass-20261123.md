# TutorNET final one-pass local integration acceptance

Date: 2026-11-23 (Asia/Saigon)

## Verdict

`PARTIAL`

The isolated candidate is source-integrated and has passing client, contract,
Compose-model, Kubernetes-render, and service-level backend gates. A full local
stack acceptance remains incomplete because Docker Desktop later failed to
bootstrap its WSL2 engine, the configured Kubernetes API refused connections,
and the Android SDK is not configured. No AWS resource was provisioned, no
Terraform apply was run, no protected runtime was stopped, and no PR was
merged.

## Candidate identity

| Item | Value |
|---|---|
| Workspace | `D:\tutor-net-local-integration-20261123` |
| Base | `origin/dev` at `586bdae8ee4a6238f3310c613c9625a105c13a58` |
| Integrated source HEAD | `4e75e996dc07295e83c1337329d5cf45ee0b9e54` |
| Candidate checkpoint HEAD | `6b58ee04e2d680e51b21c97ed2204e5b746e7818` |
| Applied order | `9480ec7` → `092c228` → `6ac07f0` |
| Worktree | Clean before the evidence-only harness/report changes; no protected workspace modified |

## Acceptance matrix

| Area | Result | Evidence | Limitation / next gate |
|---|---|---|---|
| R03 gateway/API source integration | PASS (source) | Cherry-pick completed without conflicts | Runtime acceptance remains dependent on the protected R03 evidence and post-merge stack |
| R03 P0 role-clone evidence | PASS (prior protected-workspace evidence) | `docs/evidence/pre-release-backend-api-coverage-final/r03-final-01-p0-role-clone-receipt-v1.json` | R03 P1 Profile ADMIN operations remain unproven; owner action required |
| AWS/S3 source integration | PASS (source/static, prior protected-workspace evidence) | Applied `6ac07f0`; focused object-storage test, Spotless, Terraform source checks, Kustomize, and scans were recorded in the AWS workspace | No AWS deploy/apply or account readiness claim |
| Web client install | PASS | `npm ci` | npm reported 6 audit vulnerabilities (4 moderate, 2 critical); no automatic remediation applied |
| Web client tests | PASS | 25 test files passed; 394 passed, 11 skipped, 405 total; 9 browser files skipped | Browser-dependent coverage remains unrun |
| Web lint | PASS | `npm run lint` exit 0 | None observed |
| Web production build | PASS | `npm run build` exit 0 | Vite emitted a bundle-size warning (>500 kB) |
| Android build/unit tests | BLOCKED | Gradle reached task dependency resolution | Android SDK location is not configured (`ANDROID_HOME`/`local.properties` absent); no APK or unit-test result claimed |
| Identity/Profile contract tests | PASS | `python -m pytest integration-tests/identity-profile-e2e/tests/test_contract.py -q`: 11 passed | These are contract tests, not live service tests |
| Isolated E2E harness syntax | PASS | PowerShell script parse succeeded | Full execution still requires Docker and Maven generation |
| Compose overlay model | PASS | `docker compose ... config --quiet` exit 0 | This validates client-side model only; daemon was unavailable for startup |
| Maven/Buf and backend service gates | PASS (with limitation) | Identity: 240 unit + 62 integration tests; Profile: 240 unit + 43 integration tests; Skill: 28 integration tests; Marketplace: 16 integration tests; Gateway: 44 tests. Spotless/package/SBOM gates passed after the recorded fixture correction. | Explicit low-memory `argLine` was required for Identity; this overrides JaCoCo agent injection, so coverage enforcement is not claimed |
| Isolated Identity/Profile/Kafka/MinIO runtime | PARTIAL | The corrected isolated run passed the Identity registration/outbox path, Kafka advertised-port recovery/replay/DLT paths, Mailpit flow, and 20 checks before the controlled Profile PostgreSQL recovery path failed in the earlier complete run. A clean follow-up reached the same recovery boundary after the earlier live paths passed. | Profile PostgreSQL did not become reachable on host port `25453` after `stop` → `up --wait`; the harness now uses a restart-preserving recovery path, but Docker failed before that change could be rerun. A full 25/25 result is not claimed |
| Docker/WSL environment recovery | BLOCKED | Docker was healthy earlier at 29.9.2, but the final probe returned `Docker Desktop is unable to start`; status remained `starting`. Diagnostic root cause: WSL2 `Wsl/Service/CreateInstance/0x80072746`, existing connection forcibly closed while bootstrapping `docker-desktop` | Do not restart/shutdown Docker or WSL in this run; continue in an Owner-approved maintenance window that protects the R03 runtime |
| Kubernetes render | PASS | `kubectl kustomize infrastructure/kubernetes/awsr-demo` exit 0 | No cluster runtime verification |
| Kubernetes runtime | BLOCKED | Current `kind-local-cluster` context targets `127.0.0.1:60401`, which refused connection; no k3d/k3s cluster was present. `kind` is installed but no new cluster was created after Docker failed | `k3d`, `k3s`, Helm, and kubeconform are not installed; no Kubernetes runtime or image-loading claim |
| IaC HIGH/CRITICAL config scan | BLOCKED_BY_SCANNER | Trivy reported 0 findings in 10 files | Trivy emitted a Rego `eval_conflict_error`; repository runbook requires fail-closed treatment when this diagnostic is present |
| Scoped secret scans | PASS | Trivy secret scans of `infrastructure` and Profile resources reported no findings | Coverage is scoped, not a whole-repository hosted scan |
| Resume security scan detail | BLOCKED_BY_SCANNER/RISK | Current Trivy infrastructure scan: 4 HIGH, 21 MEDIUM, 212 LOW, 14 unclassified; Checkov is not installed | The Trivy Rego `eval_conflict_error` remains a fail-closed scanner defect; HIGH findings are outstanding |
| Notion board | UPDATED_CONSERVATIVELY | `LOCAL-00` Evidence set to `STATIC_CHECKED` | Status remains `Blocked`; `GIT-JOIN-00` dependency was preserved |

## Resume execution evidence

- Git verification: candidate checkpoint `6b58ee0` is the current candidate
  commit, and integrated source `4e75e99` is an ancestor (`merge-base --is-ancestor`
  exit 0). No protected workspace was modified.
- Docker recovery before the final failure: context `desktop-linux`, Docker
  29.9.2, 20 CPUs, approximately 11.5 GiB Docker memory; WSL2 default distro
  `Ubuntu-24.04`. The final Docker Desktop state was `starting`, with the
  `docker-desktop` WSL bootstrap error recorded above.
- The candidate Compose runs used isolated ports `25452`, `25453`, `29095`,
  `21045`, `28045`, and `29110`, plus application ports `28180` and `28183`.
  Candidate containers and Java processes were cleaned only when their exact
  candidate project/JAR identity was verified.
- Buf generation and the service-level gates completed before the final Docker
  failure. A later Buf attempt was rate-limited by the public Buf registry;
  the runtime reruns therefore used the previously verified JAR artifacts and
  recorded `A04_SKIP_BUILD=true`.
- The remaining runtime recovery defect is bounded to the Profile PostgreSQL
  `stop`/recovery behavior on the Windows Docker Desktop host port. The harness
  change to `restart profile-postgres` is intentionally unclaimed until Docker
  can be restored and the test rerun.

## Changes made in this candidate

- Parameterized the Identity/Profile E2E runner ports, Compose override, project
  prefix, and test service endpoints so a future approved run can avoid the
  protected R03 ports and volumes.
- Added `integration-tests/identity-profile-e2e/compose.local-integration.override.yaml`
  with isolated local ports, fixed candidate-specific volume names, and the
  already-present local MinIO image.
- Parameterized Python E2E database and Mailpit endpoints.
- Corrected the isolated Kafka advertised listener to use the isolated host
  port, and replaced the source MinIO healthcheck with the local source image's
  supported `--version` probe.
- Added schema-table readiness before live tests, bounded Compose database
  recovery, and a Windows PowerShell fallback for safe Profile JVM identity
  validation when `jcmd` attach is denied.
- Corrected Gateway route-specific CORS behavior, added the Profile storage
  constructor injection annotation, and stabilized Identity mail-test token
  history handling. These changes were covered by the service-level gates.

The candidate includes the Gateway and Profile production fixes above plus
test-harness fixes; no contract or infrastructure production behavior was
changed by the candidate-local remediation.

## Required follow-up for a GO verdict

1. Obtain an owner-approved window in which Docker can be restarted without
   stopping the protected R03 runtime.
2. Configure the Android SDK and rerun the Android assemble/unit-test gate.
3. Restore Docker Desktop's WSL2 engine in an approved maintenance window and
   rerun the isolated Identity/Profile/Kafka/MinIO harness end to end,
   including the restart-preserving Profile PostgreSQL recovery test.
4. Run the approved K3s/MiniStack full-stack flow with strict schema and
   observability checks.
5. Resolve or independently risk-accept the Trivy policy-bundle conflict, then
   rerun the fail-closed security gate.
6. Reconcile the exact merged `dev` SHA and obtain explicit AWS approval before
   any cloud provisioning.

## Security-hardening continuation — 2026-11-25 (Asia/Saigon)

This section extends the prior checkpoint; it does not replace the 2026-11-23
history. The verified working-tree candidate is `10693c69eeae1c64e82b6386f779cdc21afbb9c1`.
The protected IDE workspace was not accessed or modified.

### Environment recovery

- Docker daemon: PASS. Context `desktop-linux`; server `29.9.2`; 20 CPUs;
  Docker memory `12342439936` bytes; no running pre-existing application
  containers were stopped or removed. Existing containers, networks, and
  volumes were inventoried read-only.
- WSL2: PASS. Default distribution `Ubuntu-24.04`, default version `2`.
- Host preflight: 20 logical CPUs, 23.63 GiB RAM, 8.91 GiB free on `D:`.
- Kubernetes: the old `kind-local-cluster` context was unreachable and no k3d
  cluster was installed. A new isolated cluster
  `kind-tutornet-int-20261125` was created with kind `v0.32.0`; API, node
  Ready, CoreDNS, CNI, and the default `standard` local-path StorageClass were
  verified. No existing cluster was modified.
- The isolated `apps`, `stateful`, `edge`, and policy manifests were applied to
  the new cluster with all application/stateful replicas remaining at the
  manifest's dormant `0`. No application image was started. The complete
  server-side dry-run remains blocked by the absent Argo CD `Application` CRD;
  this is an observability/GitOps prerequisite, not a runtime PASS.

### Source and test evidence

- Maven/Buf generation: Identity, Profile, Skill, and Marketplace
  `./mvnw.cmd -DskipTests generate-sources` each exited `0` with `BUILD SUCCESS`.
  Gateway generation exited `1` when `mvn` was not on PATH, then exited `0`
  using the installed IntelliJ Maven executable. A later Profile run was
  deliberately invoked with `-Dexec.skip=true` after the public Buf registry
  returned `Failure: too many requests`; generated sources were already
  verified and no fabricated generation result is claimed for that rerun.
- Full service unit test results from the current reports: Identity `241`,
  Profile `242`, Skill `181`, Marketplace `160`, all with `0` failures and
  `0` errors. Gateway completed `44` tests with `0` failures and `0` errors.
  Spotless checks for Identity, Profile, Skill, and Marketplace exited `0`.
- Profile gRPC retry unit suite: `4/4` passed, including bounded retries for
  transient `UNAVAILABLE`/deadline failures. Production Kafka validation tests
  passed for both Identity and Profile, including rejection of plaintext.
- Kafka security integration: Skill `SkillKafkaSecurityIT` `9/9` passed and
  Marketplace `MarketplaceKafkaSecurityIT` `9/9` passed against disposable
  TLS/SASL Kafka containers, including rejected trust/hostname/password,
  anonymous access, unauthorized writes, and outbox delivery checks.
- Identity gRPC integration: the selected lifecycle/access suite completed
  `6/6` tests with `0` failures and `0` errors. Profile gRPC TLS suite completed
  `4/4` tests with `0` failures and `0` errors. Narrow `verify` invocations
  still exit `1` when JaCoCo evaluates only the selected tests (Identity
  coverage `0.58` vs `0.60`; Profile `0.46` vs `0.60`); this is recorded as a
  quality-gate limitation, not suppressed.
- Profile-to-Identity live E2E: `ProfileIdentitySpringE2EIT` completed `3/3`
  with `BUILD SUCCESS` using disposable PostgreSQL, Kafka, S3Mock, Mailpit,
  an Identity JAR, and generated mTLS material. It proved enabled-account
  access, disabled-account fail-closed behavior, and missing-account mapping
  without REST fallback. The test now activates its existing `test` profile so
  disposable Kafka `PLAINTEXT` never weakens production validation.

### Security and infrastructure evidence

- `kubectl kustomize infrastructure/kubernetes/awsr-demo` exited `0`; static
  assertions confirmed production `SASL_SSL`, `SCRAM-SHA-256`, gRPC transport,
  required Kafka TLS mounts, Kafka authorizer settings, and dormant replicas.
- Trivy Kubernetes config scan exited `0` only because the command was run
  with `--exit-code 0`; it emitted the repository's Rego
  `eval_conflict_error` (`configMap_with_secrets.rego`, multiple outputs for
  the same input). Its reported zero-findings table is therefore
  `BLOCKED_BY_SCANNER`, not a security PASS. Checkov is not installed.
- Trivy secret scan exited `0` with no findings in the scanned repository
  paths. This is scoped evidence only.
- The production Kafka broker manifest remains dormant and is not claimed as
  runtime-secure. TLS/SASL wiring, authorizer configuration, external secret
  references, and client defaults are present, but ACL/user provisioning,
  rotation, broker startup, and observability have not been proven in the
  isolated Kubernetes cluster. The Bitnami KRaft controller/user compatibility
  constraint remains an owner-review gate.

### Continuation classification

`PARTIAL` remains the authoritative classification. Docker recovery, backend
security tests, Profile→Identity mTLS E2E, and isolated Kubernetes control-plane
validation progressed successfully, but the full application stack was not
activated, observability CRDs were unavailable, Kafka production ACL/rotation
was not runtime-proven, the Trivy Rego conflict remains unresolved, and the
JaCoCo-focused verify gates remain below threshold. No `LOCAL_FULL_STACK_GO`,
AWS apply/deploy, PR merge, protected-runtime stop, or external Gmail send is
claimed.
