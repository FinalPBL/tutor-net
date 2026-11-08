# TutorNET OPS-VM2 Phase 1 Inventory

## Status and scope

This preserves the original source audit below, with an integrated 2026-11-07 checkpoint. No live SSH, K3s, Argo, VM or connectivity evidence is claimed.

## Integrated Phase 1 matrix

| Surface | State | Evidence / boundary |
|---|---|---|
| Recovery | DONE | Original dirty worktree preserved; delivery worktree from latest dev `932608167b96754024a1c3b2f1e28023a75197eb`; original divergence 0/2, no local commits |
| Gateway | DONE source | Purpose-built WebFlux, JWT/CORS/headers, Lua limiter, HTTP/real-Redis tests; production routes disabled |
| K3s | DONE contract / runtime BLOCKED | Exact version/IP/CIDR/datastore/backup are owner inputs; no install/rebind |
| Traefik/Argo | REUSED | Existing pinned values; new manual Applications excluded from root |
| H3 | REUSED | Six manual children and approved 54Gi VM2 local-path PVCs preserved; no H3 implementation edits |
| Tailscale | DONE source | Operator 1.104.4, external OAuth Secret, CRD/IngressClass compatibility gate; no Funnel |
| VM3 | DONE contract / runtime BLOCKED | OPS3 endpoints unknown; TLS/ACL inputs, no fabricated EndpointSlices |
| Legacy source | OUTDATED | Old in-cluster business-data convention superseded; additive staging rules require narrowing before activation |
| Phase 2 | NOT RUN | Owner access/runner, endpoints, Identity/TLS, secrets, image, storage, grants and live tests required |

Five OPS2 design documents were copied byte-for-byte before reconciliation. Unrelated template edits, `.vscode/settings.json` and VM3 untracked files were not transferred or modified. See [verification](phase1-verification.md).

The remainder is the historical original audit; its Gateway/root/H3 availability statements predate the merged commits.

## Intended topology

```text
Internet/LAN -> VM1 HAProxy/TLS edge -> private App network
                                      -> VM2 K3s app plane
                                         Traefik / Argo (private)
                                         Gateway / frontend / backends (stateless)
                                      -> private Data network
                                         VM3 PostgreSQL/PgBouncer/Redis/Kafka/MinIO
```

VM2 is intended to run K3s, Traefik, Argo CD, the stateless gateway, frontend, and backend workloads. VM3 stateful services are outside K3s. The repository baseline still describes one Ubuntu VMware guest/single-node K3s and an in-cluster `tutornet-infra`; those statements must be superseded or marked historical before live deployment.

## Required decisions

| Item | Repository evidence | Required decision | State |
|---|---|---|---|
| VM addresses | No VM1/VM2/VM3 labels or addresses | Record management/public/app/data CIDRs and DNS | **UNKNOWN** |
| Hypervisor/network | VMware VMnet2/3/4 plan keeps one VM | Split, retain, or replace existing VM | **UNKNOWN** |
| TLS owner | HAProxy pass-through; Traefik docs own TLS | Termination, re-encryption, or pass-through | **BLOCKED** |
| K3s placement | Current docs place single-node K3s on existing VM | Move to VM2 after console/rollback proof | **BLOCKED** |
| Stateful placement | Current convention is in-cluster | VM3 outside K3s; supersede conflicting convention | **BLOCKED** |
| Argo access | Current systemd uses local K3s port-forward | Repoint to VM2, tailnet-only | **UNKNOWN** |
| Frontend artifact | `frontend/web/README.md` empty | Select artifact/server/image/hostname/cache | **UNKNOWN** |
| Identity | Not instantiated | Decide scope and issuer/JWKS contract | **BLOCKED** |

## Verified repository baseline

### Host and edge

- `infrastructure/host/network/README.md:3` — current deployment is one Ubuntu VMware guest.
- `infrastructure/host/network/README.md:21-36` — Public `10.20.0.0/24`, App `10.20.10.0/24`, Data `10.20.20.0/24`, Management `192.168.1.0/24` are future zones on that VM.
- `infrastructure/host/network/README.md:40-47` — protect `ens33`, K3s node IP, advertise address, and flannel interface during remote administration.
- `infrastructure/host/haproxy/README.md:3,11-21,59-83` — HAProxy outside K8s forwards to Traefik NodePorts `30080/30443`; docs say Traefik handles TLS.
- `infrastructure/host/haproxy/haproxy.cfg:11-37` — TCP mode, no certificates, hard-coded `192.168.1.10` NodePorts.
- `infrastructure/host/network/FIREWALL-MATRIX.md:3-25` — Public→App and App→PgBouncer:5432 allowed; public/data and direct application→PostgreSQL denied.

### K3s platform

- `infrastructure/kubernetes/cluster/network-zones/README.md:3-20` — single-node cluster and in-cluster `tutornet-infra`.
- `infrastructure/kubernetes/platform/traefik/values.yaml:30-44,49-80,86-119` — Kubernetes providers, NodePorts, HTTPS redirect, ACME storage, JSON logs, metrics, non-root security, persistent ACME storage.
- `infrastructure/kubernetes/platform/argocd/values.yaml:9-32,38-46,69-81` — single-replica internal Argo, ingress disabled, local Redis, redis-ha disabled, local admin.
- `infrastructure/kubernetes/cluster/namespaces/` — Argo/ingress/observability/environment namespaces; no `tutornet-infra.yaml` despite references.
- `infrastructure/kubernetes/kustomization.yaml:1-8` — excludes Profile, gateway, frontend, platform Helm installation, and stateful services.
- `infrastructure/kubernetes/environments/staging/network-policy.yaml:1-93` — DNS, same-namespace, Traefik→8080, and staging→PgBouncer:5432 only; VM3 Redis/Kafka/MinIO unproven.
- `infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml:1-27` — `dev`, self-heal, automatic prune, no stateful retention policy.

### Stateless baseline

`infrastructure/kubernetes/services/profile-service/base/` is incomplete: one replica; unresolved `REPLACE_WITH_COMMIT_SHA` image; undeclared ConfigMap/Secret references; port 8080; actuator startup/readiness/liveness probes; non-root/dropped capabilities/read-only root; `/tmp` `emptyDir`. Profile conformance records unresolved Argo inclusion, immutable image substitution, Kafka/MinIO egress, read-only filesystem/logging integration, and active-cluster verification.

## VM2 boundary

**Included:** K3s scheduling; Traefik ingress/private VM1 routing; Argo reconciliation of approved stateless resources; Spring Cloud Gateway/WebFlux; stateless frontend/backends; Kubernetes Service DNS; NetworkPolicy/RBAC/Pod Security/resources/probes/JSON logs/metrics; private tailnet-only Argo.

**Excluded:** PostgreSQL data/admin; PgBouncer data policy beyond client contract; Redis data/durability beyond limiter contract; Kafka brokers/logs/listeners/retention; MinIO data/buckets/lifecycle/console; public certificate keys unless explicitly approved; business data/migrations/JPA; durable gateway state.

## VM2-to-VM3 contract

| Dependency | Endpoint | Port | VM2 source | Security | State |
|---|---|---:|---|---|---|
| PostgreSQL/PgBouncer | `<private-DNS-or-IP>` | 5432 | Profile/approved services | TLS/auth/Secret decision | **UNKNOWN** |
| Redis | `<private-DNS-or-IP>` | 6379 | Gateway/approved services | TLS/auth/Secret decision | **BLOCKED** |
| Kafka | `<private-DNS-or-IP>` | 9092 or approved TLS | Kafka services | Listener/auth/TLS unknown | **UNKNOWN** |
| MinIO S3 API | `<private-DNS-or-IP>` | 9000 or approved TLS | Object-storage services | Secret/TLS unknown | **BLOCKED** |
| MinIO console | Management-only endpoint | 9001/admin | Operators | Admin-only | **UNKNOWN** |

Define private DNS, routes, firewall sources/destinations, TLS, auth, backup, monitoring, and failure behavior. Do not guess addresses.

## Completion checklist

- [ ] VM1/VM2/VM3 names, owners, OS, hypervisor IDs, rollback access recorded.
- [ ] VM2 addresses/DNS and interfaces/routes verified from console; no SSH-only NIC migration.
- [ ] K3s node/network/CNI/NetworkPolicy details recorded.
- [ ] VM1 TLS owner and forwarding mode accepted.
- [ ] VM3 endpoints/firewall/TLS/auth/backups/RPO/RTO accepted.
- [ ] Frontend and Identity contracts accepted.
- [ ] Gateway route and Redis policies accepted.
- [ ] Argo cleanup protections tested.
- [ ] Rendered manifests, security checks, controlled gateway tests, and rollback rehearsal pass.

## Related documents

- [`../adr/0002-spring-cloud-api-gateway.md`](../adr/0002-spring-cloud-api-gateway.md)
- [`service-route-registry.md`](service-route-registry.md)
- [`sliding-window-rate-limit.md`](sliding-window-rate-limit.md)
- [`safe-cleanup-plan.md`](safe-cleanup-plan.md)
