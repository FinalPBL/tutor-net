# TutorNET final one-pass local integration acceptance

Date: 2026-11-23 (Asia/Saigon)

## Verdict

`PARTIAL`

The isolated candidate is source-integrated and has passing client, contract,
Compose-model, Kubernetes-render, and scoped secret checks. A full local stack
acceptance was not possible because Docker Desktop became unavailable during the
first Maven `buf-generate` step, the configured Kubernetes API refused
connections, and the Android SDK is not configured. No AWS resource was
provisioned, no Terraform apply was run, no protected runtime was stopped, and
no PR was merged.

## Candidate identity

| Item | Value |
|---|---|
| Workspace | `D:\tutor-net-local-integration-20261123` |
| Base | `origin/dev` at `586bdae8ee4a6238f3310c613c9625a105c13a58` |
| Integrated source HEAD | `4e75e996dc07295e83c1337329d5cf45ee0b9e54` |
| Candidate HEAD | `c30ead5` |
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
| Full Identity/Profile/Kafka/MinIO stack | BLOCKED | First run stopped at Docker-backed `buf-generate` with Docker Desktop API error; subsequent Docker command reported “Docker Desktop is unable to start” | Do not restart Docker while protected R03 containers are running; rerun in an approved maintenance window |
| Kubernetes render | PASS | `kubectl kustomize infrastructure/kubernetes/awsr-demo` exit 0 | No cluster runtime verification |
| Kubernetes runtime | BLOCKED | Current `kind-local-cluster` context targets `127.0.0.1:60401`, which refused connection | `k3d`, `k3s`, Helm, and kubeconform are not installed |
| IaC HIGH/CRITICAL config scan | BLOCKED_BY_SCANNER | Trivy reported 0 findings in 10 files | Trivy emitted a Rego `eval_conflict_error`; repository runbook requires fail-closed treatment when this diagnostic is present |
| Scoped secret scans | PASS | Trivy secret scans of `infrastructure` and Profile resources reported no findings | Coverage is scoped, not a whole-repository hosted scan |
| Notion board | UPDATED_CONSERVATIVELY | `LOCAL-00` Evidence set to `STATIC_CHECKED` | Status remains `Blocked`; `GIT-JOIN-00` dependency was preserved |

## Changes made in this candidate

- Parameterized the Identity/Profile E2E runner ports, Compose override, project
  prefix, and test service endpoints so a future approved run can avoid the
  protected R03 ports and volumes.
- Added `integration-tests/identity-profile-e2e/compose.local-integration.override.yaml`
  with isolated local ports, fixed candidate-specific volume names, and the
  already-present local MinIO image.
- Parameterized Python E2E database and Mailpit endpoints.

These are test-harness changes only; no production service, gateway, contract,
or infrastructure behavior was changed by the candidate-local remediation.

## Required follow-up for a GO verdict

1. Obtain an owner-approved window in which Docker can be restarted without
   stopping the protected R03 runtime.
2. Configure the Android SDK and rerun the Android assemble/unit-test gate.
3. Run the isolated Identity/Profile/Kafka/MinIO harness end to end and retain
   its generated evidence.
4. Run the approved K3s/MiniStack full-stack flow with strict schema and
   observability checks.
5. Resolve or independently risk-accept the Trivy policy-bundle conflict, then
   rerun the fail-closed security gate.
6. Reconcile the exact merged `dev` SHA and obtain explicit AWS approval before
   any cloud provisioning.
