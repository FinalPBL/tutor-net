# H3 observability deployment runbook

## Scope and ownership

This runbook covers the H3 observability workloads on VM2's K3s cluster. VM3
continues to own the stateful business services PostgreSQL, Redis, MinIO, and
Kafka. H3 does not move those services, schedule onto VM3, or use VM3 as an
observability storage backend.

| Component | Placement | Persistence |
|---|---|---|
| Grafana | VM2 K3s | 2Gi `local-path` PVC |
| Prometheus | VM2 K3s | 20Gi `local-path` PVC |
| Alertmanager | VM2 K3s | 2Gi `local-path` PVC; preserves silence and notification state |
| Loki | VM2 K3s | 20Gi `local-path` PVC |
| Tempo | VM2 K3s | 10Gi `local-path` PVC |
| OpenTelemetry Collector | VM2 K3s DaemonSet | No PVC; reads node-local `/var/log/pods` |

The five PVCs request 54Gi in total. Confirm at least approximately 75Gi of
free disk on VM2 before synchronization. `local-path` is node-local, not a
shared VM2/VM3 storage integration: node or disk loss can make persisted
metrics, logs, traces, and Grafana state unavailable or unrecoverable. No
replication or backup mechanism is configured by this H3 package.

## Preconditions

Do not sync a child Application until its prerequisites are ready:

1. Confirm this revision is merged to the repository branch tracked by the root
   Argo CD Application and that the root Application has reconciled the six
   child Application resources. The root may auto-sync; workload Applications
   are deliberately manual-sync.
2. Confirm VM2's K3s `local-path` StorageClass is available and the free-disk
   planning target above is met. Do not substitute VM3 storage or assume VM3 is
   a K3s node.
3. Provision the referenced `grafana-admin` Secret through the approved
   out-of-band secret process. Do not place its values in Git or this runbook.
4. Have the Tailscale Kubernetes Operator installed and approved separately.
   The manifests use the `tailscale.com/v1alpha1` cluster-scoped `ProxyGroup`
   API, the `tailscale` IngressClass, and operator-managed proxy Pods in the
   `tailscale` namespace. This H3 API shape was checked against Operator chart
   1.104.4; verify the installed CRDs, RBAC, and version before syncing the
   observability config Application. The H3 package does not install or
   configure the operator or its credentials.
5. Confirm Tailnet MagicDNS and HTTPS certificate provisioning are enabled,
   and that owner-approved Tailnet ACLs/Grants authorize only intended users
   to access Grafana. No Funnel is used or authorized. Until the access policy
   is explicitly approved, Grafana access remains blocked.

## Manual synchronization order

Use the Argo CD UI to sync each child Application individually, reviewing its
diff first. The six child Applications have no automated sync policy and are
not overridden by an ApplicationSet. Sync in this order:

1. `tutornet-observability-config` — NetworkPolicies, dashboards, Collector
   ServiceAccount, ProxyGroup, and Tailscale Ingress. The Tailscale Operator
   prerequisite must already be present.
2. `tutornet-loki`.
3. `tutornet-tempo`.
4. `tutornet-otel-collector`.
5. `tutornet-prometheus`.
6. `tutornet-grafana`.

The order is an operator procedure, not an Argo dependency guarantee. Do not
enable automated sync on the child Applications as a shortcut.

## Acceptance checks after an approved sync

- Confirm each Application's sync/health state and review the generated PVCs,
  StorageClass, pod placement, and storage usage on VM2.
- Confirm Grafana remains an internal ClusterIP Service and the Tailscale
  Ingress resolves only through the approved Tailnet policy. Do not publish or
  record a generated MagicDNS FQDN here.
- Confirm the Tailscale proxy can reach Grafana through the exact NetworkPolicy
  selector and that unauthorized Tailnet identities cannot.
- Confirm Prometheus scrape and rule health, Collector file-log parsing and
  exporter health, Loki ingestion/retention, Tempo receiver/retention, and
  dashboard provisioning. Do not infer telemetry success from pod readiness.
- Keep browser tracing, Profile Service metrics access, and application OTLP
  export blocked until their owners approve and implement the missing contracts.

## Rollback

Revert the reviewed Git change and manually sync the affected child
Applications through Argo CD. Preserve PVCs unless a separately approved data
disposal/recovery decision exists. Do not use ad-hoc `kubectl` edits or remove
storage as a troubleshooting shortcut.
