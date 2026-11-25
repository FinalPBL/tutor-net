# Observability GitOps applications

This directory contains the static Argo CD application declarations for the
Phase 3 observability stack. The root application tracks the `dev` revision of
`https://github.com/FinalPBL/tutor-net.git` and composes this directory through
`infrastructure/kubernetes/kustomization.yaml`.

The config application targets `infrastructure/kubernetes/observability`.
Chart applications use the official upstream repositories and multi-source
values from `infrastructure/observability/helm/<component>/values.yaml`.

## Verification status

`targetRevision` values are provisional pins copied from
`infrastructure/observability/versions.lock.yaml`; the five pinned charts have
passed local lint/template validation. The six child Applications deliberately
omit automated sync, and no ApplicationSet overrides that choice. The root
Application may auto-sync the child declarations only. Local rendering does
not prove Argo sync, cluster admission, or telemetry ingestion.

The config Application includes the Grafana Tailscale Ingress and cluster-scoped
ProxyGroup. Sync it only after the externally managed Tailscale Operator, its
CRDs/RBAC, MagicDNS/HTTPS, and owner-approved Tailnet ACLs/Grants are ready.
The Tailscale API shape was checked against Operator chart 1.104.4. See
[`../../../observability/DEPLOYMENT-RUNBOOK.md`](../../../observability/DEPLOYMENT-RUNBOOK.md).
