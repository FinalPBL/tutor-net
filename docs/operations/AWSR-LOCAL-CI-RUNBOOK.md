# TutorNET AWSR local CI/security runbook

This runbook replaces hosted execution for the AWSR source gates when GitHub Actions credits are unavailable. It does not replace the repository workflows, CodeQL, runtime integration, or an independent security review.

## Safety contract

Run only on the AWS migration workspace. The runner defaults to a scratch directory on `C:` and never invokes Docker, K3s, MiniStack, Terraform `plan/apply/destroy/refresh`, AWS APIs, or the R03 workspaces. It records the tested SHA and preserves stdout, stderr, command lines, exit codes, and JSON evidence.

```powershell
Set-Location D:\tutor-net-aws-k3s-predeploy-20261120
& .\scripts\ci\local-awsr-acceptance.ps1
```

The runner writes `AWSR-P06-LOCAL-CI-ACCEPTANCE-REPORT.md` in the repository and machine-readable evidence beneath `C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120\<run-id>`. A non-zero process exit or a `LOCAL_ACCEPTANCE_BLOCKED` verdict is evidence that delivery must stop.

## Hosted-to-local mapping

| Hosted job | Local mapping | Boundary |
|---|---|---|
| Detect Changed Paths | Git status, protected-path check, scope check, `git diff --check` | Directly reproducible |
| Prepared infrastructure / AWSR source | AWSR validator, Kustomize, Kubeconform, Terraform, Helm and observability verifier | Directly reproducible, subject to schema/tool coverage |
| Security / secret detection | Trivy secret scan plus isolated Gitleaks v8.28.0 when present | Findings and false positives are retained; no equivalent coverage is silently claimed |
| Independent IaC security | Isolated Checkov 3.2.495 for AWSR Kubernetes and Terraform | Checkov findings remain blocking evidence; it does not replace Trivy |
| CodeQL SAST | Report local CodeQL availability; no substitute is called CodeQL | Hosted-only unless CodeQL is installed and configured |
| Dependency vulnerability scan | Trivy Terraform/config checks and available local dependency tools | Coverage must be stated per tool |
| Gateway build/security | Not run in AWSR local CI | R03/application scope and Docker dependent |
| Golden template, service matrix, generator smoke | Not run | Outside AWSR scope and may build/run Docker or R03 code |
| MinIO image build/publish | Not run | Docker and registry side effects prohibited |
| OPS2 chart download/source gate | Existing pinned local charts and AWSR validators | No network download is required or performed |

## Required interpretation

The runner is fail-closed. It marks missing optional-but-required security coverage as `BLOCKED`, marks strict Kubeconform missing CRD schemas as `BLOCKED`, and marks Trivy Kubernetes output as `BLOCKED` when stderr contains Rego/policy evaluation errors, even if Trivy returns exit code 0 or reports no findings. AWSR acceptance uses vendor-derived schemas generated from the pinned Argo CD 10.9.4 and Tailscale operator 1.104.4 chart CRDs; the no-schema Kubeconform invocation is diagnostic only. Negative controls from the existing P06 evidence directory remain supporting evidence and must still detect unsafe ConfigMap and Kafka fixtures.

The isolated Gitleaks and Checkov executables live under `C:\Users\ASUS-PRO\p06-lci-awsr-scratch-20261120\security-tools-20261120`. Gitleaks scans the infrastructure tree; Checkov scans AWSR Kubernetes and Terraform separately. Checkov is independent corroboration, not a waiver for Trivy. CodeQL remains a hosted-only scope item unless a configured local CodeQL database is available.

Static checks do not establish Kafka startup, TLS/SASL interoperability, Profile-to-Identity HTTPS integration, telemetry delivery, EC2 stop/start behavior, or AWS readiness. Those remain post-merge integration and owner-authorized deployment gates. The final K3s + MiniStack full-stack test requires both R03 and AWS branches merged into `dev` and a fresh integration workspace.

## Evidence retention

Do not delete a run directory until its report has been reviewed. Do not clean the global Trivy cache, Docker data, provider installations, R03 workspaces, or unknown directories. If disk recovery is required, preserve reports and command output first and obtain explicit owner approval for cleanup candidates.
