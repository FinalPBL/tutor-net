# TutorNET observability — Phase 3

## Status

**STATIC / NOT DEPLOYED.** The pinned charts and local manifests are reviewed
desired state, not evidence that the stack has been installed or that telemetry
is being ingested. There are no secrets or external alert receiver credentials
in this directory. Alertmanager remains an internal ClusterIP-only component;
no external alert receiver or public alerting endpoint is configured.

See [DEPLOYMENT-RUNBOOK.md](DEPLOYMENT-RUNBOOK.md) for the approved VM2
placement, local-path capacity target, manual synchronization order, and
deployment prerequisites. Local validation does not prove cluster admission,
policy enforcement, or runtime telemetry.

## Repository evidence

- The cluster namespace manifest declares `observability` at
  `infrastructure/kubernetes/cluster/namespaces/observability.yaml`; it is
  included by `cluster/namespaces/kustomization.yaml`.
- The Kubernetes root Kustomization composes the cluster foundations and
  `gitops/observability`, which renders static Argo Applications. It does not
  directly render observability workloads; the pinned charts have passed local
  rendering, while live Argo sync remains pending.
- The Argo CD bootstrap Application at
  `infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml` points at
  `infrastructure/kubernetes` on the `dev` revision. That is desired-state
  configuration only; no Argo sync or live-cluster result is claimed here.
- The root Application may auto-sync its child Application declarations. All
  six observability child Applications remain manual-sync; no ApplicationSet
  overrides that safety boundary.
- The Profile Service base exists under
  `infrastructure/kubernetes/services/profile-service/base/`, but it is **not
  root-composed**. Its deployment uses the placeholder image
  `ghcr.io/finalpbl/tutor-net/profile-service:REPLACE_WITH_COMMIT_SHA`.

## VM placement and storage

- **VM2 owns the K3s observability workloads.** Grafana (2Gi), Prometheus
  (20Gi), Alertmanager (2Gi), Loki (20Gi), and Tempo (10Gi) each request a
  `local-path` PVC on VM2. The total request is **54Gi**; plan for at least
  approximately **75Gi free disk** before synchronization. Alertmanager's PVC
  preserves silence and notification state across pod restarts.
- **The OpenTelemetry Collector is stateless** and runs as a DaemonSet on the
  K3s node(s). It reads `/var/log/pods` and exports to Loki and Tempo; it has no
  PVC and no Kubernetes API enrichment/RBAC dependency.
- **VM3 remains the owner of the stateful business services PostgreSQL, Redis,
  MinIO, and Kafka.** H3 does not relocate them, use VM3 as an observability
  store, or assume VM3 is a K3s node.
- `local-path` is node-local, not replicated or shared storage. A node or disk
  failure can make observability state unavailable or unrecoverable. No
  remote-storage integration or backup mechanism is configured by this H3
  package.

## Target telemetry flows

These are target flows, not currently verified runtime flows:

- **Metrics:** Profile Service Micrometer metrics at
  `/actuator/prometheus` → Prometheus scrape/storage → Grafana dashboards and
  alerts. The endpoint is included in the service actuator configuration, but
  the service's default `DENY_ALL` security mode means metrics access is not
  open by default. The staging default-deny policy also requires an explicit,
  reviewed network path for a Prometheus scraper.
- **Logs:** structured application/container JSON logs → a node/pod log
  collection path and OpenTelemetry Collector → Loki → Grafana. The Collector
  and Loki desired state is present and locally rendered; live collection and
  ingestion have not been verified.
- **Traces:** instrumented application spans and propagated context → an
  application OTLP exporter/endpoint → OpenTelemetry Collector → Tempo →
  Grafana. The Profile Service currently has no app OTLP exporter, OTLP
  endpoint configuration, or telemetry agent in its Kubernetes deployment, so
  this flow is only a target.

CAP-18 (`POST /api/v1/client-logs/batch`) is optional client-log ingestion. Its
records are logs, **not distributed traces**; CAP-18 does not establish span
creation, trace propagation, or live trace ingestion.

The sanitized Profile Service fixture preserves the service, request,
correlation, trace, span, level, and severity fields; it contains no credentials
or sensitive values.

## Collector, alerts, and retention guardrails

- Collector pipelines retain `memory_limiter` and `batch`; exporter-level
  `retry_on_failure` is configured for the Tempo and Loki exporters. The invalid
  generic `retry` processor is not configured.
- Collector Kubernetes identity is parsed from the container log file path.
  The Collector ServiceAccount has token automount disabled and no
  `ClusterRole` or `ClusterRoleBinding`.
- Prometheus uses an internal ClusterIP **Service port 80**, while its selected
  Prometheus pod listens on **port 9090**. Pod-facing NetworkPolicy rules use
  9090; Service clients use the Service port. Alertmanager (9093), Collector
  (8888), Loki (3100), and Tempo (3100) use their rendered pod-facing ports.
  The Profile Service (8080) scrape remains disabled and has no NetworkPolicy
  exception.
- The Profile Service scrape is disabled with
  `PENDING_DISABLED_PROFILE_SCRAPE`; its target and `/actuator/prometheus`
  metrics path remain preserved as desired-state text only. No authentication
  bypass is configured.
- Grafana dashboards are mounted from the two existing ConfigMaps and loaded by
  file providers. The Kubernetes API-dependent dashboard sidecar and its RBAC
  are disabled.
- Grafana is exposed only through a Tailscale Kubernetes Operator L7 Ingress
  backed by a `ProxyGroup`; NetworkPolicy allows only that ProxyGroup's pods to
  reach Grafana. The operator, MagicDNS/HTTPS prerequisites, and Tailnet
  ACL/Grants are external prerequisites. No Funnel, public Ingress, NodePort,
  or LoadBalancer is configured.
- Its static rule file contains four alert rules: two foundational safe alerts—
  `up == 0` for 5 minutes and
  `prometheus_config_last_reload_successful == 0` for 5 minutes—and two
  provisional schema-dependent metric alerts for Spring/Micrometer HTTP 5xx and
  OTel exporter failures. All four remain static-only; no schema, render, or
  live-cluster proof is claimed. Each carries severity, service, component, and
  runbook annotations.
- Loki's provisional retention target is configured at
  `loki.limits_config.retention_period`, with the compactor retention/delete-request
  settings beside it; Tempo's provisional local block retention target is under
  `config.compactor.compaction.block_retention`. These are declarative desired
  state only and do not establish live log or trace retention.
- `VERIFY_BEFORE_DEPLOY`: after an approved sync, validate local-path PVC
  binding and free disk, the external Tailscale Operator/Tailnet policy, and
  live Loki OTLP/HTTP ingestion and label mapping. Local chart rendering does
  not establish these runtime properties.

These safeguards are static desired state only. They do not prove live
telemetry, alert delivery, Tailnet authorization, or an external alert receiver.
No Helm install, kubectl apply, Argo sync, live deployment, or live-cluster
verification is performed or claimed by this worktree.

## Profile Service contracts and blockers

The service-owned OpenAPI document is
`services/profile-service/docs/openapi.json`. The local integration proposal
(`services/profile-service/docs/profile/integration-contract.proposal.md`)
describes provisional Identity HTTP access, the `identity.user-events.v1`
provisioning topic, and the `profile.events.v1` change topic. These are local
proposals, not proof that the external Identity or Search contracts are agreed
or deployed.

Before observability can be verified against Profile Service, the following
blockers must be resolved:

1. The Profile Service base is not included by the Kubernetes root
   Kustomization.
2. The deployment still has a placeholder image tag.
3. The base has no matching `profile-service-config` ConfigMap or
   `profile-service-secret` Secret; the deployment references both.
4. The deployment has no applied namespace binding. `tutornet-staging` exists
   as a static namespace foundation, but the Profile Service is not composed
   into it.
5. The application defaults to `DENY_ALL`, so the metrics endpoint is not
   scrapeable without an explicit security decision and access rule.
6. `tutornet-staging-default-deny` blocks ingress and egress by default. No
   Prometheus egress or Profile Service ingress exception is configured;
   Profile deployment, security, and OTLP blockers remain unresolved.
7. No application OTLP exporter, OTLP endpoint, or application/sidecar/DaemonSet
   telemetry agent is configured.
8. Profile application OTLP export and the approved browser/Gateway tracing
   path are not configured. These remain separate from the H3 file-log pipeline.

Until these blockers and the verification gates are addressed, there is **no
live ingestion claim** for metrics, logs, or traces.

## Status vocabulary

| Label | Meaning |
|---|---|
| **VERIFIED** | Directly evidenced in committed source, test, or static configuration. Not proof of a live cluster, running workload, or rendered chart. |
| **PROPOSED** | Desired-state or target design recorded in static YAML/values, pending chart schema/render validation, owner approval, or deployment. |
| **BLOCKED** | Not yet evidenced, or depends on an external decision, deployment, or agent that has not provided its result. Do not treat BLOCKED items as configured or functional. |

## Component status matrix

| Area | Status | Evidence / Blocker |
|---|---|---|
| Namespace `observability` | VERIFIED | `infrastructure/kubernetes/cluster/namespaces/observability.yaml` included by `cluster/namespaces/kustomization.yaml`. |
| Root Kustomization includes `gitops/observability` | VERIFIED | `infrastructure/kubernetes/kustomization.yaml` line 9. |
| Argo CD GitOps Applications (6 total) | VERIFIED | `infrastructure/kubernetes/gitops/observability/` — config + Prometheus, Grafana, Loki, Tempo, Collector Apps. All `targetRevision: dev`; merge/promotion required before Argo can see files. |
| Helm chart pins and release names | VERIFIED | Exact pinned charts passed local lint/template validation; rendered Service/PVC/probe names and ports are recorded in the handoff. Pins remain provisional and do not imply deployment. |
| Prometheus configuration | VERIFIED | `helm/prometheus/values.yaml` — single replica, internal ClusterIP Service port 80 / pod port 9090, 7-day retention, static scrape jobs, and four alert rules; the pinned chart renders locally. No live proof. |
| Prometheus scrape: Profile Service | BLOCKED | Disabled with `PENDING_DISABLED_PROFILE_SCRAPE`. Profile deployment, image, ConfigMap/Secret, namespace binding, security mode, and metrics path are unresolved. |
| Grafana datasources and dashboards | VERIFIED | `helm/grafana/values.yaml` — internal ClusterIP, out-of-band `grafana-admin` Secret reference, file-provider provisioning from the two existing ConfigMaps, and three datasource UIDs. |
| Grafana Tailnet access | PROPOSED | Tailscale L7 Ingress targets the rendered `tutornet-grafana:80` Service through a `ProxyGroup`. Operator installation, MagicDNS/HTTPS, and owner-approved Tailnet ACLs/Grants remain prerequisites; no Funnel. |
| Loki | VERIFIED | `helm/loki/values.yaml` — SingleBinary, filesystem, 168h retention target, no public gateway; the pinned chart renders locally. Runtime OTLP/HTTP ingestion and label mapping remain unverified. |
| Tempo | VERIFIED | `helm/tempo/values.yaml` — 1 replica, filesystem, 72h block retention, OTLP gRPC/HTTP receivers; the pinned chart renders locally. No application OTLP exporter is configured; Pipeline B is target-only. |
| OpenTelemetry Collector | VERIFIED | `helm/otel-collector/values.yaml` — DaemonSet, read-only `/var/log/pods`, filelog+CRI+JSON metadata from paths, `memory_limiter`, `batch`, Loki+Tempo exporters, separate logs/traces pipelines. No Kubernetes API enrichment. |
| Collector API permissions | VERIFIED | `collector-rbac.yaml` defines only the token-automount-disabled ServiceAccount; no ClusterRole or ClusterRoleBinding is composed. |
| H3 persistence target | VERIFIED | Owner-approved 54Gi of VM2 `local-path` PVC requests, with an approximately 75Gi free-disk planning target. Binding and node/disk durability require live preflight. |
| NetworkPolicy (observability namespace) | VERIFIED | Default-deny + DNS + narrow internal rules; Grafana ingress only from the Tailscale ProxyGroup in the `tailscale` namespace to pod port 3000. No NodePort or LoadBalancer. Enforcement requires live cluster. |
| Golden Platform structured logs (H1) | VERIFIED | `PlatformLogEvent`, `PlatformEventLogger`, `ClientLogIngestionService` committed. CAP-18 client logs are **not** distributed traces; `ClientLogIngestionService` does not create spans. |
| Browser tracing / OTLP receiver-proxy | BLOCKED | No browser tracer, approved receiver/proxy, public telemetry ingress, browser OTLP key, or H1 T02 implementation found. CORS missing `traceparent`/`tracestate`. |
| W3C `traceparent`/`tracestate` propagation | BLOCKED | Not in committed CORS allowed-header list. Gateway forwarding and browser→backend end-to-end propagation are UNKNOWN / PENDING. |
| Privacy allowlist | BLOCKED | Key masking and bounds exist in `LogSanitizer`; a complete formal allowlist and PII-free guarantee are not proven. |
| Runtime telemetry (metrics, logs, traces) | BLOCKED | No Helm install, kubectl apply, Argo sync, scrape, log collection, or trace ingestion has been performed or claimed. |
| SCM delivery (commit/PR) | BLOCKED | No commit or PR has been created. Controller is confirmed bound to the correct H3 worktree. Staged delivery requires explicit authorization. |

## Provisional components

The exact provisional chart pins are recorded in
[`versions.lock.yaml`](versions.lock.yaml). Each pinned chart was downloaded,
linted, and rendered locally; the lock remains provisional and intentionally
contains no digests or secrets. No runtime or live-cluster verification is
claimed.

## Phase 2 deployment handoff (blocked / proposed)

This handoff is a review checklist for a future GitOps deployment. It does not
authorize deployment and does not claim that any runtime prerequisite is met.
Each item is classified as **VERIFIED**, **PROPOSED**, or **BLOCKED** from the
current repository evidence.

| Checklist item | Status | Evidence / required action |
|---|---|---|
| Repository prerequisites and native validation | VERIFIED | Static verifier, dashboard JSON checks, PyYAML parsing, and local `kubectl kustomize` rendering passed; these are local-only checks. |
| Helm-native validation | VERIFIED | Exact pinned charts passed local `helm lint` and `helm template`; rendered Service/PVC/probe names and ports were inspected. Live compatibility and ingestion remain unverified. |
| `observability` namespace | VERIFIED | Namespace manifest exists and is composed by `cluster/namespaces/kustomization.yaml`; live admission is not proven. |
| Proposed deployment order: config → Loki → Tempo → OTel Collector → Prometheus → Grafana | PROPOSED | Use this manual order for review and dependency planning; Argo Applications do not encode the order. |
| Argo CD child synchronization | VERIFIED | The root Application may auto-sync child Application declarations; all six workload/config child Applications omit automated sync, and no ApplicationSet overrides them. Manually sync in the documented order. |
| Grafana admin Secret | BLOCKED | `grafana-admin` is an out-of-band `existingSecret` reference. Provision and verify it through the approved secret-management process; never generate or commit its value here. |
| Collector Kubernetes API permissions | VERIFIED | The Collector has no Role/ClusterRole binding and its ServiceAccount disables token automount. |
| Profile Service prerequisites | BLOCKED | Placeholder image, missing ConfigMap/Secret, missing root composition/namespace binding, `DENY_ALL` metrics access, disabled scrape, and absent application OTLP export remain unresolved. |
| PVC/storage and retention | PROPOSED | VM2 `local-path` PVC requests total 54Gi, including Alertmanager's 2Gi persistent silence/notification state; confirm the approximately 75Gi free-disk target, StorageClass, PVC binding, and effective retention during approved preflight. Node-local failure limits are documented. |
| NetworkPolicy review | VERIFIED | Default-deny, DNS, internal service paths, and Tailscale ProxyGroup-to-Grafana ingress are rendered and statically checked. Live CNI enforcement remains unverified. |
| Profile scrape policy | VERIFIED | `PENDING_DISABLED_PROFILE_SCRAPE` remains disabled. Do not enable it or add an authentication bypass until Profile security, deployment, connectivity, and owner approval exist. |
| Health and readiness checks | PROPOSED | Prometheus, Grafana, Loki, Tempo, and Collector probes are declared. Verify chart schemas, rendered ports, and live health before relying on them. |
| Metrics checks | PROPOSED | Verify Prometheus self/target scrapes, rule evaluation, metric names/labels, and Grafana Prometheus queries after deployment; no live metrics are claimed. |
| Logs checks | PROPOSED | Verify `/var/log/pods` collection, CRI/JSON parsing, Loki OTLP/HTTP compatibility, label mapping, retention, and Grafana log queries; no live logs are claimed. |
| Traces checks | BLOCKED | No approved browser/Gateway receiver, Profile/backend OTLP exporter, W3C propagation, or live Collector→Tempo path exists. Client-log ingestion remains separate from tracing. |
| Grafana checks | PROPOSED | Verify the out-of-band Secret, datasource UIDs/URLs, file-provider dashboard provisioning, Loki/Tempo correlation, and Tailscale ACL-restricted access. |
| Rollback | PROPOSED | Roll back only through reviewed Git history/GitOps desired state and Argo reconciliation; do not use ad-hoc cluster edits or filesystem restoration. |
| Operational boundary | VERIFIED | This handoff performs no deployment, SSH, secret generation, `kubectl apply`, Helm install, Argo sync, or runtime test, and makes no runtime-success claim. |
