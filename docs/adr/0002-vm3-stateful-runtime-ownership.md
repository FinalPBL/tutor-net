# ADR-0002: VM3 Stateful Runtime Ownership

## Date
2026-11-06

## Status
Proposed — Phase 1 source-only decision; Phase 2 requires explicit operator approval.

## Context

TutorNET's target placement is:

- **VM1:** HAProxy, ingress, TLS, and edge networking.
- **VM2:** K3s, Argo CD, Traefik, frontend/backend workloads, and the Spring Cloud API Gateway.
  VM2 must not host business PostgreSQL, PgBouncer, Redis, Kafka, or MinIO stateful workloads.
  H3 telemetry PVCs and Argo control-plane dependencies retain their separately
  approved VM2 ownership; neither is a VM3 business service.
- **VM3:** PostgreSQL databases owned one per service, PgBouncer, Redis for the Gateway's
  shared sliding-window limiter, Apache Kafka, MinIO/S3, persistent application data,
  backups, and host security.

The checked-in Argo root application (`infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml`)
targets the `dev` branch and enables automated prune and self-heal. Putting VM3 stateful
resources in that tree would allow Argo to reconcile or prune data-plane resources that
have a different owner. Before this Phase 1 package, the repository had no VM3 Ansible roles, inventory, or
playbooks. The current `infrastructure/ansible/vm3/` package is a validation-only,
unapplied contract; it is not evidence of a VM3 runtime. The existing Profile Compose
file is explicitly a local development reference, not evidence of a VM3 runtime. No approved live inventory has been supplied; all runtime
claims below remain UNKNOWN.

## Decision

1. **Ansible-managed host services and systemd are the sole proposed source of truth for
   VM3** once the Phase 2 change is separately approved. Each component has an explicit
   role, storage, service unit, and backup boundary.
2. **Checked-in Compose remains local/CI-only.** If inventory finds an existing
   working VM3 Compose runtime, preserve it. Compare native/systemd package and
   mount ownership, upgrade/rollback, health and secret handling against Compose
   image/volume ownership, pinning and restart behavior. Select one owner after
   approval; never start systemd copies beside an existing runtime.
3. **Argo CD/Kustomize/Kubernetes do not manage VM3 stateful services.** No VM3 Kafka,
   PostgreSQL, PgBouncer, Redis, MinIO StatefulSet/PVC/Secret/ConfigMap is to be added
   to the Argo tree. VM2 Kubernetes workload resources remain VM2-owned.
4. **Kafka target is KRaft, combined broker/controller, one VM3 node, explicitly single-node
   and non-HA.** Kafka metadata and partition logs require separate verified persistent
   mounts. ZooKeeper, external storage plugins, tiered storage, and a metadata database
   are not required by default.
5. **Redis scope is only the future API Gateway rate limiter.** It is not a general domain
   store, Profile cache, or substitute for PostgreSQL.
6. **This ADR authorizes no live operation.** It does not authorize SSH writes, package
   installation, systemd changes, database writes, Kafka formatting/upgrades/topic or
   offset changes, object mutation, data copying, PV/PVC deletion, or endpoint cutover.

## Consequences

The boundary prevents controller conflicts and makes the host state reviewable as
Ansible/systemd IaC, while preserving Argo for VM2 application workloads. It also makes
VM3 a single operational boundary: disk, firewall, TLS, credentials, service ordering,
backups, and restore drills must be owned and evidenced there.

A one-node Kafka broker/controller is not HA. A VM or disk failure can make unreplicated
partitions and metadata unavailable or lost; encrypted off-host backups and restore tests
are mandatory mitigations, not replicas. Redis limiter counters may reset after restart;
the Gateway failure policy must be decided in a separate ADR.

Before Phase 2, the owner must supply verified VM3 identity, mounts, service versions and
mode/data, VM2 routes and DNS/TLS names, secret delivery/rotation, off-host backup target
and encryption key custody, RPO/RTO, and a signed approval ID and runner. Phase 1 source
rollback is a Git revert; it must not trigger destructive data rollback.
