# ADR: AWSR local k3d and future single-node AWS K3s boundary

**Status:** proposed for review
**Date:** 2026-11-20
**Scope:** AWSR-01 through AWSR-07 design boundary only

## Decision

TutorNET workloads use Kubernetes everywhere. Local validation targets k3d/K3s
when an independently owned Docker daemon is available. The future AWS demo
targets a self-managed, single-node K3s installation on an On-Demand EC2 host
with EBS storage. Terraform will own EC2, EBS, security groups, IAM and budget
interfaces in AWSR-09; Helm/Kustomize/Argo own Kubernetes workloads.

No AWS resource is provisioned by this ADR.

## Workload model

| Plane | Placement | Contract |
|---|---|---|
| Edge | K3s Traefik plus Java Gateway | Gateway remains fail-closed until digest, routes, credentials, egress and TLS are approved |
| Applications | `tutornet-staging` | Exactly Identity, Profile, Skill and Marketplace; HTTP `8080`; optional gRPC `9090` only when configured |
| Stateful data | `tutornet-infra` or an explicitly approved data namespace | One authoritative database/schema owner per service; durable PVCs; no automatic prune |
| Observability | Existing H3 child Applications | Prometheus, Alertmanager, Grafana, Loki, Tempo and OTel Collector retained |
| Local AWS emulator | Separate MiniStack service | Synthetic S3/SES subset only; never a Kafka data-plane replacement |

Kubernetes Service DNS is the service-discovery mechanism. No Eureka or Config
Server is introduced. Service-owned Flyway migrations remain in the services;
the infrastructure layer does not duplicate tables or run `flyway clean`.

## Persistence and safety

Every stateful workload requires a named PVC, stable identity, startup/readiness
checks, bounded resources, non-root security where supported, and a documented
backup/restore path. `local-path` is acceptable for disposable k3d checks only;
future AWS storage must be EBS-backed. Stateful resources must use no-prune
annotations or an equivalent operator policy. One node is not HA and loss of the
host or EBS volume can lose availability and local data.

Kafka must be a real single broker/controller with stable broker identity and
correct internal/advertised listeners. MiniStack's AWS API emulation does not
replace Kafka. MinIO remains a private S3-compatible endpoint; console access
is separate and non-public.

## Cost categories and open decisions

Cost must be benchmarked before choosing a region, instance class or budget:

- EC2 running compute and any stopped-instance storage/IPv4 charges;
- EBS capacity, performance/IOPS, snapshots and S3 backup storage;
- public IPv4/EIP, DNS and network egress/traffic;
- observability PVC capacity, retention, IOPS and Alertmanager/Grafana state;
- paid support, monitoring and any future load-generation traffic.

Open decisions are the AWS region, instance class, EBS size/IOPS, backup
retention, public ingress model, DNS ownership, TLS issuer, and approved spend
ceiling. No guessed cost cap is recorded.

## Deployment and restore runbook shape

1. Preflight a migration-owned AWS account/subscription-equivalent boundary,
   quotas, IAM role, security groups, EBS capacity and an approved maintenance
   window.
2. Provision only through the owner-approved Terraform plan (AWSR-09).
3. Install the pinned K3s version and restrict the API endpoint; apply the
   reviewed namespaces, policies and manually synced/pinned Applications.
4. Start stateful services before application workloads; confirm PVC binding,
   migrations, broker identity and synthetic health checks.
5. For shutdown, quiesce application traffic, flush/stop Kafka and databases,
   snapshot or otherwise verify backup evidence, then stop the host.
6. For restore, provision a replacement host, restore the K3s server token and
   datastore backup, attach/restore EBS snapshots, validate database ownership,
   replay Kafka only from an approved offset plan, and run the evidence ledger.

No step above has been executed against AWS or VM3 in this branch.
