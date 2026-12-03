# OPS2 prepared source

These directories are deliberately **not composed by the active root**. Neither
merging nor validating this source deploys the Gateway or Tailscale Operator.
Argo bootstrap ownership is separate from application ownership. The Gateway
AppProject restricts its namespace and kinds; the Operator needs reviewed
cluster CRD/RBAC privileges and uses the bootstrap project. Both Applications
are manual-sync, without automated prune, self-heal or deletion finalizers.
Never add an ApplicationSet that overrides these policies.

`gateway/` renders a restricted, zero-replica Deployment and ClusterIP Service.
It grants no Kubernetes API permissions. Routes, origins, public Ingress and
external egress are disabled until owner inputs pass the Phase 2 gates. Replace
the non-release image input with the tested/published immutable digest before
scaling to two replicas. Single-node replicas improve process availability,
not host availability. Rollout uses maxUnavailable=0; allow surge resources.

`tailscale/values.yaml` uses chart 1.104.4 and precreated `operator-oauth` with
`client_id` and `client_secret` keys. The chart creates the `tailscale`
IngressClass, CRDs and controller RBAC. H3 owns the Grafana ProxyGroup and
Ingress; do not duplicate them. Approve tag ownership, grants, MagicDNS and
HTTPS before sync. Funnel is forbidden. There is no Kubernetes API proxy.

Traefik (chart 41.6.0) and Argo CD (chart 10.9.4) reuse existing platform values.
Do not install a second bundled K3s Traefik. Argo's private control-plane Redis
and H3's five 54Gi local-path PVCs are approved exceptions to the stateless
business-workload rule. Preserve both. See [Phase 2 runbook](../../../docs/ops/phase2-runbook.md).
