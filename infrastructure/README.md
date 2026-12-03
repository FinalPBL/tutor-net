# infrastructure/

This directory owns **deployment and environment infrastructure** for TutorNET.

It does **not** own business code.

---

## Structure

```
infrastructure/
├── compose/         ← Docker Compose stacks for local/integration environments
├── kubernetes/      ← Kubernetes manifests and Helm charts
└── observability/   ← Observability stack configuration (OTel, Prometheus, Grafana)
```

---

## VM3 Phase 1 ownership

VM3 business PostgreSQL, PgBouncer, Redis, Kafka and MinIO remain outside K3s
and Argo CD. The [VM3 validation package](ansible/vm3/README.md) and
[ownership ADR](../docs/adr/0002-vm3-stateful-runtime-ownership.md) contain the
source-only contract. They install nothing and authorize no live operation.
H3 telemetry and its approved VM2 PVCs retain their existing ownership.

## What Lives Here

### infrastructure/compose/

Multi-service Docker Compose stacks for local development and CI integration.

Individual services have their own `compose.yaml` for single-service development.
This directory holds **shared infrastructure stacks** used across multiple services:
- Shared PostgreSQL (development only — each service owns its own schema/database)
- Kafka and Zookeeper
- Redis cluster
- Elasticsearch
- Neo4j
- MinIO
- OpenTelemetry Collector

**Important:** Shared compose stacks are for **development convenience only**.
In production, each service has an independently deployed database.

### infrastructure/kubernetes/

Kubernetes manifests and configuration for production deployment.

This directory will hold:
- Deployment manifests per service
- Service and Ingress resources
- ConfigMap and Secret references (never actual secrets)
- Namespace definitions
- RBAC resources

**Service discovery:** Use Kubernetes Service DNS rather than Eureka or a
service registry. Do not introduce Eureka without a justified ADR.

### infrastructure/observability/

Observability stack configuration:
- OpenTelemetry Collector configuration
- Prometheus scrape configurations
- Grafana dashboard definitions
- Alert rules

---

## What Does NOT Live Here

- Business source code
- Business Flyway migrations
- Service application configuration (lives inside each service)
- Actual secrets or credentials (use a secrets manager or `.env.local`)
- Eureka Server, Config Server, Saga Service, or similar pattern-driven infrastructure
  unless justified by an explicit ADR

---

## Current State

Concrete observability artifacts now exist under `infrastructure/observability/`
and `infrastructure/kubernetes/`, including provisional Helm values, Argo CD
Application declarations, Kustomize resources, dashboards, alert rules,
NetworkPolicies, and static verification and deployment-handoff documentation.
The Collector uses a token-automount-disabled ServiceAccount without RBAC; its
log metadata comes from file paths. These are desired-state artifacts only;
they do not imply Argo synchronization, cluster admission, or live telemetry.

The H3 workloads and their local-path PVCs are scoped to VM2's K3s cluster.
VM3 retains PostgreSQL, Redis, MinIO, and Kafka; H3 does not relocate those
services or depend on VM3 storage. The six child Applications are manual-sync;
the root Application may auto-sync only the child declarations. See
`observability/DEPLOYMENT-RUNBOOK.md` for preflight, capacity, Tailscale
prerequisites, and sync order. Do not create deployment stacks for all 13
services prematurely.
