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

No infrastructure artifacts have been created yet.
Populate subdirectories only when concrete infrastructure is needed for
a running service or integration environment.

Do not create deployment stacks for all 13 services prematurely.
Infrastructure is created when services are implemented and need to run.
