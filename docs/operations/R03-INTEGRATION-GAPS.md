# R03 integration gaps for AWSR-00..07

This branch leaves R03-owned application source and fixtures untouched.

| Gap | Current source evidence | Required post-R03 reconciliation |
|---|---|---|
| Non-placeholder images | `infrastructure/kubernetes/ops2/gateway/workload.yaml` uses `PHASE2_INPUT_REQUIRED`; Profile uses `REPLACE_WITH_COMMIT_SHA` | Publish reviewed immutable image digests for Gateway and each of the four services; update only migration overlays after owner approval |
| Application configuration | Service `application.yml` files bind DB, Redis, Kafka, SMTP, MinIO, JWT and optional gRPC through environment variables | Confirm exact Secret/ConfigMap keys, values generated out-of-band, and startup validation for each service |
| Security mode | Identity/Profile/Skill/Marketplace default to `DENY_ALL`; Gateway health is deliberately limited | R03 must provide approved JWT issuer/JWKS/audience, TLS identities, and endpoint tests before any route or replica activation |
| Metrics and OTLP | Services expose health/metrics/prometheus in source; H3 contract records Profile scrape/OTLP as blocked | Add an owner-approved internal scrape/OTLP path and tests; do not open public telemetry endpoints |
| gRPC TLS | Identity and Skill declare optional gRPC `9090` and SPIFFE-style allowed identities | Confirm certificate SANs, trust bundles, client identities and NetworkPolicy ports; no plaintext fallback |
| Messaging flags | Profile defaults Kafka/outbox on; other services differ | Confirm per-service capability decisions and broker ACL/topic ownership before StatefulSet tests |
| Gateway routes/Redis | OPS2 deliberately has empty routes and missing egress | Reconcile route contract, Redis endpoint/TLS and fail-closed rate limiter behavior; preserve `replicas: 0` until approved |
| Profile/Identity transport | `infrastructure/kubernetes/awsr-demo/apps/workloads.yaml:36` requires HTTPS for `identity-service:8080`, while `services/identity-service/src/main/resources/application.yml:60-61` exposes HTTP and no server TLS | R03 must either provide the approved internal TLS termination/server contract or approve a narrow application-side transport change; AWSR keeps HTTPS and `DENY_ALL` rather than downgrading to HTTP |
| AWSR stateful egress | AWSR NetworkPolicies now allow only the four named staging workloads to exact infra pod/port pairs | R03 must preserve workload labels and service contracts when images/configuration are published; no broad namespace-wide access may be reintroduced |

No backend-contract gap was silently fixed. Any required application change must
be proposed to the R03 owner with exact source paths and tests before merge.
