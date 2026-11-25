# OPS2 Phase 1 source verification — 2026-11-07

## Recovery and integration

The original `D:\tutor-net-ops-vm2-k3s` worktree remains on
`task/ops-vm2-k3s-gateway` at `30ff63d312cf294e9273abd2da4b2234ea1a49fc`.
Its two modified template files, `.vscode` file, five OPS2 design documents and
untracked VM3 files were preserved. No staged changes or unpublished commits
were present. Original divergence from dev was 0 ahead / 2 behind.

No existing OPS2 delivery worktree existed. One was created at
`D:\tutor-net-ops-vm2-delivery`, branch `task/ops-vm2-phase1-delivery`, directly
from latest dev `932608167b96754024a1c3b2f1e28023a75197eb`. Only the five OPS2
design documents were copied before reconciliation; unrelated WIP was not
transferred. Trusted SCM fetch on resume confirmed the same dev and 0/0
divergence. No rebase, reset, clean, stash, force push or unrelated worktree edit.

The original OPS2 prompt and historical architecture DOCX were available and
read. Latest owner instructions preserve H3's VM2 telemetry PVCs, superseding
the older prompt's telemetry placement restriction. OPS3 is validation-only;
its merge is not proof of running VM3 services.

## Implemented source

- Purpose-built Java 21 / Boot 4.1.1 / Cloud 2025.1.3 WebFlux Gateway. Jackson
  BOM 3.1.7 reuses the existing repository patch pin. No business database,
  JPA/Flyway, token issuance or duplicate template application.
- Explicit validated Service DNS path/method registry; overlapping policies,
  open-proxy targets and absolute-form requests rejected. JWT signature,
  issuer/audience/subject/expiry validation; configurable scopes/token relay;
  exact CORS origins, forwarded-header stripping and stateless security.
- Redis TIME/Lua sorted-set sliding window, route/actor HMAC keys, unique
  entries and TTL. All failures close with bounded 503; quota rejections are
  429 with Retry-After/remaining/reset. No VM2 business Redis or local fallback.
- Finite connection pool, timeouts, declared/chunked body limits, health probes,
  structured logs, trace/request/correlation IDs. Explicit W3C propagator keeps
  tracing propagation active when exporting is disabled. No automatic retries;
  streams stay disabled pending a route-specific contract.
- Restricted Gateway namespace/ServiceAccount/workload, Secret refs, resources,
  probes, scheduling and rollout policy. Manual Gateway/Operator Applications
  remain outside the active root. Gateway replicas=0; release image, public
  Ingress and external egress require verified inputs. There is no live rollout.
- Existing Traefik/Argo values reused. Tailscale 1.104.4 prepared values use an
  external OAuth Secret. H3's six manual children, Tailnet-only Grafana and
  local-path storage remain unchanged. No Funnel.
- VM3 consumer contracts, offline activation preflight, legacy no-delete cleanup
  plan and [Phase 2 operator runbook](phase2-runbook.md).

## Validation ledger

| Gate | Result | Evidence |
|---|---|---|
| Maven clean verify | PASS | Maven 3.9.16 / Java 21; `mvn -B -ntp spotless:apply -U clean verify`; 19 tests, 0 failures/errors/skips; Spotless and executable JAR/SBOM generation passed |
| Routing/security/limits | PASS | Real HTTP/JWKS/backend fixtures; JWT missing/invalid/expired/wrong audience, forbidden paths, CORS, spoofed forwarding, actor isolation, timeout 504, disabled streams, trace continuity, raw proxy target 400, declared/chunked body ceilings |
| Redis sliding window | PASS | Real Redis 7.4.2 fixture; 80 concurrent checks across two independent limiter instances admit exactly 7; TTL/expiry, HTTP 429/Retry-After and paused-Redis 503 with bounded latency |
| Preflight tests | PASS | `python -m unittest discover -s infrastructure/kubernetes/ops2/tests -v`; 3 tests; missing/unsafe inputs and fixture profile blocked, complete synthetic record accepted |
| Runtime-input example | BLOCKED as intended | `python infrastructure/kubernetes/ops2/preflight.py infrastructure/kubernetes/ops2/phase2-inputs.example.json` exits 2 and lists missing owner inputs; never connects to a host |
| YAML/JSON/XML | PASS | 11 OPS2/application YAML files with duplicate-key rejection, CI YAML, input/chart JSON and Maven XML parsed |
| Offline Kustomize | PASS | Active root 29 resources; Gateway 8; OPS2 GitOps 3; H3 configuration 16; no cluster connection |
| Offline Helm | PASS | Traefik 41.6.0, Argo CD 10.9.4, Tailscale Operator 1.104.4 lint/template; archive SHA-256 checked against `charts.lock.json` |
| Tailscale/H3 compatibility | PASS static | H3 ProxyGroup validates against the chart's served v1alpha1 CRD; tailscale IngressClass rendered; Grafana uses Tailnet Ingress and no Funnel; OAuth values absent |
| Argo/RBAC/network/Secret safety | PASS static | Six H3 children and two prepared OPS2 children lack automated sync/finalizers; Gateway has no API role binding/token mount; default-deny policies, Secret refs, probes, resources and restricted container verified |
| Container build/smoke | PASS local | Final JAR image builds; user 10001, read-only filesystem, dropped capabilities and no-new-privileges; liveness 200 and default-deny 401; temporary smoke container removed |
| Trivy SBOM | PASS | Trivy 0.74.0; fixable HIGH/CRITICAL scan returns 0 after Jackson patch. Initial five HIGH findings in 3.1.5 were resolved by 3.1.7 |
| Trivy prepared IaC | PASS | HIGH/CRITICAL scan of `infrastructure/kubernetes/ops2` has zero findings |
| Trivy scoped secrets | PASS | Gateway, OPS2 infrastructure and operational docs each have zero secret findings; build output excluded |
| Trivy final image | PASS offline archive | Full local image archive scan has zero fixable HIGH/CRITICAL findings. Direct engine scan timed out during layer analysis; local `docker save` plus offline scan completed successfully |
| Ownership/untracked/whitespace | PASS | Explicit OPS2 allowlist; tracked and untracked UTF-8 files inspected; no generated artifacts or unrelated implementation; `git diff --check` |
| CI | NOT RUN | New workflow verifies source/image without publishing/deploying; runs on PR/workflow_dispatch. No approved PR creation tool is available locally |
| VMware/SSH/K3s/Argo/VM3/Tailnet runtime | NOT RUN | Explicit Phase 2 boundary; no live connectivity, readiness, deployment or production-secret claims |

The source verifier is
`infrastructure/kubernetes/ops2/tests/verify_source.py --helm <helm> --charts <cache>`;
install the pinned small Python dependencies from its `requirements.txt`.
It consumes exact pre-fetched chart archives and uses offline `kubectl kustomize`,
not live Kubernetes commands. The CI workflow reproduces these steps.

Image scan command: `docker save --output target/phase1-image.tar tutor-net/api-gateway:phase1`, then `trivy image --input target/phase1-image.tar --offline-scan --skip-db-update --skip-java-db-update --skip-version-check --timeout 5m --quiet --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --exit-code 1 --format json --output target/trivy-image.json`. The archive and reports stay ignored. This is a real local image scan, not a live K3s check.

One earlier trace test demonstrated that Boot's export-disabled configuration
selected a no-op propagator: an explicit W3C propagator and observation-context
log IDs fixed it. Overlapping-route and raw absolute-target regressions were
also observed failing before their guards passed. Unit body/header fixtures
stub only absent native transport; real headers/bodies remain exercised and the
absolute-target test uses an actual TCP request to the Gateway.

## Scope and delivery

Only `gateway/**`, the Gateway template README, `docs/ops/**`, the Gateway ADR,
`infrastructure/kubernetes/ops2/**`, the historical infrastructure-convention
notice and `.github/workflows/ops2.yml` belong to this delivery. Existing active
root/platform/H3/OPS3 implementation is unchanged. Generated JARs, logs, SBOMs,
scan reports and Python caches are ignored; no credentials are committed.

Trusted SCM owns commit/push. The branch is intended for **one Draft PR to dev**,
with no merge authorization. If PR tooling remains unavailable, return the
pushed branch and exact commit for ChatGPT to create that Draft PR. A compare
link is not a created PR, and a local PASS is not CI or live-cluster evidence.

## Runtime prerequisites

Exact K3s version/host identity/CIDRs/datastore and restore proof; owner-approved
PowerShell/SSH runner and console rescue; VM1 TLS/proxy/certificate contract;
Identity issuer/JWKS/audience/scopes and frontend origins; VM3 TLS endpoints,
ACLs/CA/secrets/firewalls; image publication/digest; narrow egress and closure of
legacy additive direct-backend allowances; H3 capacity/local-path readiness;
Tailscale OAuth/grants/MagicDNS/HTTPS and manual sync approval. Test two actual
Gateway Pods and the end-user path separately in Phase 2. None is inferred from
the source or local fixtures.
