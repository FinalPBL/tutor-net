# AWSR-00 source inventory and change map

**Review date:** 2026-11-20
**Repository:** `D:/tutor-net-aws-k3s-predeploy-20261120`
**Branch:** `feat/aws-k3s-predeploy-20261120`
**Audited HEAD:** `0f483fc75a2d383820bb3f36f5ded8711b0e0606`
**Scope:** AWSR-00 through AWSR-07; AWSR-08/09/10 are not marked complete.

## Ownership and safety boundary

This work belongs to the Infrastructure and System Docs components. No files
under `services/**`, `gateway/**`, `contracts/**`, frontend code, or R03 test
fixtures were changed. The golden template remains a non-deployed foundation.

The branch was clean at the start of the audit. CodeGraph is not present, so
the inventory uses the repository's documented `rg`/Git workflow.

## Actual deployable source

| Workload | Source path | Runtime contract found | Current infrastructure status |
|---|---|---|---|
| API Gateway | `gateway/api-gateway/` | HTTP `8080`; health probes; Redis/JWKS configuration in OPS2 manifest | OPS2 workload exists but is fail-closed: `replicas: 0`, empty routes, placeholder image, secret references |
| Identity | `services/identity-service/` | HTTP `8080`; optional gRPC `9090`; PostgreSQL, Redis, Kafka, Mailpit SMTP; default `DENY_ALL` | No Kubernetes Deployment base found |
| Profile | `services/profile-service/` | HTTP `8080`; PostgreSQL, Redis, Kafka/outbox, MinIO, Identity REST/gRPC inputs | Deployment/Service base exists; image/config/secret composition remains incomplete |
| Skill | `services/skill-service/` | HTTP `8080`; optional gRPC `9090`; PostgreSQL, Redis, Kafka/SASL inputs | No Kubernetes Deployment base found |
| Marketplace | `services/marketplace-service/` | HTTP `8080`; optional Skill gRPC `9090`; PostgreSQL, Redis, Kafka inputs | No Kubernetes Deployment base found |

The repository contains four business service directories, not thirteen
deployable services. The remaining logical bounded contexts are future work and
must not receive phantom Deployments.

## Reuse / patch / new / defer map

| Path or area | Classification | Evidence and decision |
|---|---|---|
| `infrastructure/kubernetes/cluster/namespaces/` | REUSE | Existing namespace foundation; `tutornet-infra` is referenced by policy but no `tutornet-infra.yaml` file currently exists. This is a concrete consistency gap, not permission to invent a stateful rollout. |
| `infrastructure/kubernetes/components/microservice-defaults/` | REUSE | Existing Kustomize component supplies common TutorNET labels. |
| `infrastructure/kubernetes/services/profile-service/base/` | REUSE/PATCH-LATER | Existing HTTP port/probe/security shape is useful, but image and ConfigMap/Secret resources are not release-ready. |
| `infrastructure/kubernetes/ops2/gateway/` | REUSE/PROTECT | Preserve fail-closed interlocks, placeholder image, empty routes, and default-deny egress. |
| `infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml` | PROTECT | Existing root tracks `dev` with automated prune/self-heal. It must not be used for this migration cluster. |
| `infrastructure/kubernetes/gitops/bootstrap/awsr-root.yaml` | NEW | Added as a pinned, manually controlled, no-prune migration bootstrap declaration. It does not activate Gateway routes or create credentials. |
| `infrastructure/kubernetes/gitops/observability/` | REUSE | Existing child Applications and dashboard/network-policy resources are retained; runtime remains unverified. |
| `infrastructure/observability/helm/` and `versions.lock.yaml` | REUSE | Existing locked chart values and five-PVC H3 contract are retained; Helm binaries are unavailable locally. |
| `infrastructure/ansible/vm3/` and `docs/operations/vm3/` | READ-ONLY REFERENCE | Historical VM3 PostgreSQL/PgBouncer/Redis/Kafka/MinIO ownership contract. No host access or Ansible execution was performed. |
| Four service Deployments/Services/ConfigMaps | NEW | `infrastructure/kubernetes/awsr-demo/apps/` adds source-derived configuration, probes, non-root security, service accounts and external Secret/TLS references. All replicas and images remain gated. |
| PostgreSQL/PgBouncer/Redis/Kafka/MinIO source | NEW | `infrastructure/kubernetes/awsr-demo/stateful/` adds gated StatefulSets/Deployment, gp3 PVCs, TLS references, stable Services, no-prune annotations and backup/recovery policy. |
| Terraform AWS source | NEW/DEFERRED APPLY | `infrastructure/terraform/awsr-demo/` adds disabled-by-default EC2/EBS/IAM/SG/Backup/Budget/SSM source. AWSR-09 still owns final provisioning review. |
| MiniStack/k3d source | NEW/DEFERRED RUNTIME | `infrastructure/kubernetes/awsr-demo/k3d-config.yaml`, `infrastructure/local/awsr/` and `scripts/awsr-k3d-preflight.ps1` prepare source only. Runtime is deferred to the third merged integration workspace. |

## Architecture mapping

```text
legacy VM1 edge -> K3s Traefik + Java Gateway (still fail-closed)
legacy VM2 apps/H3 -> reused K3s workload and H1/H2/H3 observability contracts
legacy VM3 stateful design -> future K3s StatefulSets/PVCs; VM3 itself untouched
```

The future AWS demonstration target is one On-Demand EC2 host with EBS-backed
single-node K3s. It is not HA, is not yet sized, and is not provisioned here.

## Contradictions and blockers

1. `infrastructure/kubernetes/INFRASTRUCTURE-CONVENTION.md` describes both an
   in-cluster `tutornet-infra` layout and a superseding VM3 ownership model.
   The VM3 contract and OPS2 runbook are the current historical reference; the
   document needs a later owner-approved reconciliation.
2. NetworkPolicy permits `tutornet-infra`, but that namespace manifest is
   missing from the current namespace kustomization.
3. The root Argo Application tracks `dev` with prune/self-heal; the migration
   bootstrap added here is pinned and manual, but it still requires review
   before any cluster operator uses it.
4. Profile has a Deployment base but no complete ConfigMap/Secret/image
   composition. The other three services have application contracts but no
   Kubernetes workload base.
5. H3 values and dashboards are static only. No scrape, OTLP, Loki, Tempo,
   Alertmanager, or Grafana runtime result is claimed.

## Resource planning boundary

The existing H3 contract requests five PVCs totaling 54 GiB: Grafana 2 GiB,
Prometheus 20 GiB, Alertmanager 2 GiB, Loki 20 GiB, and Tempo 10 GiB. JVM
services, Kafka, PostgreSQL, Redis, MinIO, and the collector add CPU/RAM/disk
demand that has not been benchmarked. Therefore no 8/16 GiB host claim or AWS
instance class is proposed.
