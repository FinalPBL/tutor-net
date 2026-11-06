# Phase 3 observability static checks

`verify-observability.ps1` is a fail-closed, static-only check. It verifies that
required desired-state files exist, the six child Applications remain
manual-sync, Collector/Prometheus/Loki Kubernetes API access stays disabled,
the approved Tailscale Ingress/ProxyGroup shape is exact, chart default
components and host ports remain constrained, disabled Profile scraping has no
NetworkPolicy exception, dashboard payloads parse as JSON, and obvious
credential/public-exposure regressions are absent. Chart pins record local Helm
lint/template results separately from unverified runtime state.

It does **not** install charts, render Helm, render Kustomize, contact Argo or a
Kubernetes API, prove NetworkPolicy enforcement, or prove live metrics/logs/
traces. A successful static check is not live telemetry evidence. The verifier uses
text-shape and JSON checks only; it is not a YAML parser, Kubernetes API schema
validator, Helm values-schema validator, Helm renderer, Kustomize renderer, or
runtime integration test.

## Status vocabulary

| Label | Meaning |
|---|---|
| **VERIFIED** | Directly evidenced in source/configuration or by this static checker. It does not prove rendering, deployment, or runtime behavior. |
| **PROPOSED** | Desired-state configuration awaiting chart schema/render validation or owner approval. |
| **BLOCKED** | Unevidenced or dependent on a missing external implementation, approval, chart/tool, or live environment. |

The H3 evidence uses these labels for the following boundaries:

- **VERIFIED:** file topology, pinned version text, dashboard JSON shape,
  token-disabled Collector ServiceAccount with no RBAC, manual child sync, and
  exact private Tailscale Ingress/ProxyGroup configuration.
- **PROPOSED:** VM2 local-path PVC binding, retention, Tailnet ACL authorization,
  Profile Service integration, and runtime Collector/Loki/Tempo interoperability.
- **BLOCKED:** external Tailscale Operator/ACL readiness, Profile Service
  deployment/security/OTLP, browser/Gateway W3C propagation, Argo sync, and live
  telemetry acceptance.

The Profile Service fixture is representative Logstash JSON only. CAP-18 client
logs remain logs and do not establish distributed tracing. Profile application
OTLP export is intentionally not configured in Phase 3.
