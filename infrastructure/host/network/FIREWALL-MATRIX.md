# TutorNet Firewall Matrix — Proposed, Not Applied

**Status: `PHASE1_BLOCKED` / `PHASE2_NOT_AUTHORIZED`**

This is a source contract, not proof of live enforcement. Replace every
`OWNER_SUPPLIED_*` value with verified inventory data before rendering any
firewall change. The companion `firewall-policy.example.yml` is intentionally
guarded against placeholders and cannot be applied as-is.

## Allowed

Management -> VM1
- SSH 22 only from the approved Tailscale/management source set
- HAProxy administration only through the approved management path

Management -> VM2
- Kubernetes API 6443 only from the approved management source set
- Traefik/Argo administration remains private and separately authorized

Management -> VM3
- SSH and approved operator ports only through the approved management path

Client -> VM1
- TCP 80/443 only on the verified public/uplink interface

VM1 -> VM2
- TCP 80/443, or the explicitly approved Traefik listener ports
- Source restricted to the verified VM1 egress address/range

VM2 -> VM3
- PostgreSQL/PgBouncer only on the approved private port and source range
- Redis/Kafka/MinIO only after their individual TLS/auth/source contracts are approved

VM3 local service boundary
- PostgreSQL 5432 is private/local as approved; PgBouncer is the application entry point

Approved outbound from VM1/VM2/VM3
- DNS, NTP, and OS/package/container-registry endpoints only as explicitly required

## Denied

Public/Internet -> VM2 management, Kubernetes API, Argo CD, Grafana, metrics, or dashboards
Public/Internet -> VM3, PostgreSQL, PgBouncer, Redis, Kafka, MinIO API/admin
Public -> internal microservices or VM3 stateful services
Application workloads -> PostgreSQL directly when PgBouncer is the approved boundary
VM1 -> VM2/VM3 management ports not listed in the approved change

## Required evidence before activation

Verified NIC/MAC/IP/route inventory, VM2 listener and source restriction,
certificate/SNI ownership, management access and console rescue, rendered
allow/deny test results, rollback checkpoint, and named approval. Synthetic
policy review is not runtime enforcement evidence.
