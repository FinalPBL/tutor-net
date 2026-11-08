# Phase 1 Safe Cleanup and Rollback Plan

## Status and authorization boundary

**Documentation-only no-delete plan.** This plan authorizes no SSH, kubectl, deployment, Argo sync, scale-down, prune, host change, data migration, deletion, or destructive operation. It is safe only as a review sequence. Any execution requires a separately approved change record naming the operator, exact resources, maintenance window, rollback owner, and data owner.

## Objective and intended ownership

Preserve all authoritative data and recovery artifacts while moving or rolling back stateless VM2 edge/application resources. The intended Phase 1 ownership is:

```text
VM1: HAProxy / TLS edge
VM2: K3s / Traefik / Argo / gateway / frontend / stateless backends
VM3: PostgreSQL / PgBouncer / Redis / Kafka / MinIO and stateful storage
```

The repository baseline still describes one VM/single-node K3s, an in-cluster `tutornet-infra` stateful convention, and an Argo root with automated `prune: true` and `selfHeal: true`. The topology mismatch and prune behavior are blockers, not reasons to delete old resources.

## Non-negotiable no-delete rules

Never delete, clean, reinitialize, reformat, detach, or prune any of the following under this plan:

- PostgreSQL databases, schemas, WAL/archive files, data directories, backups, snapshots, or migration history;
- PgBouncer configuration, auth material, pools, or recovery credentials;
- Kafka broker identity, KRaft metadata, logs, topics, offsets, retention settings, or backups;
- MinIO disks, buckets, object metadata, lifecycle configuration, versioned objects, or backups;
- Redis data unless a separately approved owner decision classifies it as disposable; limiter state is not assumed disposable;
- Kubernetes StatefulSets, PVCs, PVs, VolumeSnapshots, storage classes, persistent mounts, Secrets, backup objects, or stateful namespaces;
- Traefik `acme.json` and its persistent volume until certificate ownership is explicitly transferred;
- Argo repository credentials, AppProject access, GitHub App keys, Tailscale/management credentials, or recovery access;
- VM disks, snapshots, NICs, routes, K3s datastore, or node identity.

Prohibited broad patterns include `kubectl delete --all`, namespace or label-selector deletion, `helm uninstall` where stateful ownership is possible, filesystem removal of data paths, VM disk operations, and removing desired state while Argo automated prune is active. Direct `kubectl apply` is prohibited while Argo owns the resource unless an approved emergency/change procedure explicitly suspends ownership and records reconciliation consequences.

## Read-only inventory first

Before any change, perform only approved read-only collection and save evidence:

1. Record branch, revision, Argo Application/AppProject, source path, target revision, sync policy, resource tree, owners, and exact proposed stateless resource list.
2. Record VM1/VM2/VM3 identities, owners, IP/DNS, interfaces, routes, firewall paths, K3s node identity, Traefik entry points, gateway/frontend/backend versions, and VM3 service ownership.
3. Record rendered manifests, image digests, Secret/ConfigMap **names only**, NetworkPolicies, RBAC, storage references, ACME volume identity, and current route registry revision.
4. Capture health baselines for HAProxy/Traefik/Argo/K3s/stateless workloads and VM3 services, plus synthetic public/authenticated/mutation/upload/stream checks.
5. Record current logs, metrics, traces, events, and Argo sync/prune history without copying credentials or sensitive bodies.

If live SSH/kubectl access, ownership, topology, a resource owner, or a deletion boundary is unknown, stop. Unknown is not permission.

## Backup and restore verification gate

Do not proceed until the data owner supplies backup IDs, timestamps, checksums, retention, and isolated restore evidence for:

- PostgreSQL databases/WAL and PgBouncer recovery configuration;
- Kafka metadata, topic/configuration/offset export and broker recovery procedure;
- MinIO bucket/object inventory, versioning/lifecycle state, backup/replication, and sample-object restore;
- Redis persistence/disposability classification, backup/restart behavior, and limiter-state decision;
- Traefik ACME state and renewal credentials;
- Argo/K3s recovery access, GitOps repository access, and VM snapshots where required.

A backup without an isolated restore test is not a verified rollback path. Never place credentials or secret values in the record.

## Argo prune interlock and resource ownership

The current root Application uses project `default`, tracks Git `dev`, enables `automated.prune: true` and `selfHeal: true`, and sets `allowEmpty: false`/`PruneLast=true`. Before any desired-state removal or stateless retirement:

1. Establish an explicit AppProject with approved source repositories and destination namespaces.
2. Separate VM2 stateless application ownership from VM3/stateful ownership and ensure VM3 resources are not represented as Argo-owned Kubernetes resources.
3. Obtain an approved prune interlock: suspend automated prune for the affected application or use reviewed, tested resource-retention protections. `PruneLast` is ordering, not preservation.
4. Render and inspect the complete resource graph in an isolated/rehearsal environment; identify owner references, PVC/PV relationships, Secrets, namespaces, ACME state, and shared Services.
5. Confirm Argo will not delete stateful resources, namespaces, storage, backups, or credentials as a side effect of removing a stateless base.
6. Keep `allowEmpty: false` and require review of namespace, StatefulSet, PVC/PV, Secret, snapshot, and storage-class changes.

If this interlock cannot be demonstrated, do not retire anything. Automated reconciliation must not race a manual cleanup.

## VM3 cutover sequence

The VM3 cutover is a separately approved topology operation, not a cleanup shortcut:

1. Approve VM3 service ownership, private DNS, firewall source/destination, TLS/authentication, Secret delivery, persistence, monitoring, backups, and restore evidence.
2. Bring up or verify VM3 services without modifying or deleting the existing stateful source; validate PostgreSQL/PgBouncer, Redis, Kafka, and MinIO independently.
3. Validate VM2-to-VM3 connectivity from the approved source with bounded TLS/authentication and service-specific NetworkPolicies; never expose VM3 endpoints to public routes.
4. Migrate service configuration through reviewed GitOps/Secret delivery and immutable application versions; preserve the old path during the rollback window.
5. Run read-only data checks and controlled application tests. Do not declare cutover complete from DNS/configuration alone.
6. Keep legacy in-cluster stateful documentation/resources untouched until the data owner approves retirement in a separate record. Repository references to `tutornet-infra` are not proof of live resources and do not authorize duplicates.

## Validation gate

After a stateless change or cutover, verify and retain evidence for:

- VM1 TLS/forwarding and Traefik redirect/upgrade behavior;
- gateway route allowlist, JWT 401/403 behavior, CORS/security headers, trace/correlation propagation, and safe error mapping;
- Profile and other approved Service DNS targets, timeout/circuit/retry policy, uploads, WebSocket/SSE, and body/header limits;
- Redis sorted-set limiter boundary, headers, fail-closed outage, public-read exception, multi-instance atomicity, and no local fallback;
- startup/readiness/liveness probes, graceful drain, JSON logs, metrics, OTel traces, and secret redaction;
- VM3 database schema/data/migration history, Kafka topics/offsets, MinIO objects, Redis policy, backups, and ACME state;
- Argo sync status and events showing no unexpected prune/deletion;
- rendered manifests, immutable image/SBOM/security evidence, and exact changed resource list.

Failure or missing evidence stops the change. Do not repair an application problem by deleting/recreating stateful services.

## Approved stateless rollback

If validation fails:

1. Stop new traffic to the affected route or enter the approved maintenance response.
2. Drain in-flight HTTP requests within the documented termination budget; communicate a policy for active WebSocket/SSE streams.
3. Disable the affected registry entry if safe; restore the last known-good immutable gateway/frontend/backend image and configuration through reviewed GitOps.
4. Restore the last known-good route, Secret/ConfigMap reference names, NetworkPolicy, and ingress configuration without changing secret values in Git.
5. Re-run the full validation gate and compare logs/metrics/traces.
6. If data integrity is uncertain, stop application changes and invoke the data-owner restore procedure. Never delete data to force green health.
7. Preserve revisions, Argo events, backup IDs, test results, and timestamps for the incident record.

Rollback does not remove PV/PVC/StatefulSet/Secret/backup/ACME/VM3 objects and does not permit direct kubectl apply while Argo still owns them.

## Separate legacy-stateful retirement approval

Only after the Phase 1 cutover is stable, backups/restores are proven, ownership is explicit, and a separate data-destruction approval exists may the owner evaluate retirement of legacy in-cluster stateful docs/resources. That later record must identify each exact resource, data disposition, retention period, backup verification, dual-control approval, and recovery deadline. This plan itself never authorizes that retirement.

The retirement review must explicitly distinguish documentation cleanup from resource deletion. Removing a stale document is not permission to prune a live object; deleting a desired-state reference while Argo prune is enabled is a potentially destructive operation.

## Related records

- [`../adr/0002-spring-cloud-api-gateway.md`](../adr/0002-spring-cloud-api-gateway.md)
- [`inventory-vm2.md`](inventory-vm2.md)
- [`service-route-registry.md`](service-route-registry.md)
- [`sliding-window-rate-limit.md`](sliding-window-rate-limit.md)
- `infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml`
- `infrastructure/kubernetes/INFRASTRUCTURE-CONVENTION.md`
- `infrastructure/host/haproxy/haproxy.cfg`
