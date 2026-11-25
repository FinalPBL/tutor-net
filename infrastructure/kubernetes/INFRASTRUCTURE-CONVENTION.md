# TutorNET Kubernetes Infrastructure Convention

> Historical convention superseded for OPS2/OPS3: business PostgreSQL/PgBouncer, Gateway Redis, Kafka and MinIO belong on VM3 outside K3s. The endpoints below are historical, not approved client inputs. Preserve legacy data pending approved migration. Argo control-plane Redis and H3 VM2 telemetry PVCs are separate exceptions. See [VM3 contract](../../docs/operations/vm3/external-services-contract.md) and [OPS2 runbook](../../docs/ops/phase2-runbook.md).

## Purpose

This document defines the Kubernetes infrastructure contract for TutorNET.

The goal is to provide predictable service discovery, namespace boundaries,
database ownership, and infrastructure endpoints for all TutorNET microservices.

## Cluster layout

TutorNET uses one Kubernetes cluster for the project environments.

```text
Kubernetes Cluster
├── tutornet-infra
│   ├── PostgreSQL
│   ├── Redis
│   ├── Kafka
│   └── MinIO
│
└── tutornet-staging
    └── TutorNET business microservices
```

## Infrastructure namespace

Shared infrastructure components are deployed into:

```text
tutornet-infra
```

The namespace is reserved for infrastructure used by multiple TutorNET
services.

## Application namespace

Business microservices for the staging environment are deployed into:

```text
tutornet-staging
```

Examples include:

```text
profile-service
identity-service
skill-service
```

A service requires a different namespace only when a documented isolation
requirement exists.

## PostgreSQL

PostgreSQL is shared as an infrastructure instance.

The database ownership model remains database-per-service.

Each business service owns its authoritative PostgreSQL database and must not
read another service's database directly.

Standard PostgreSQL endpoint:

```text
postgresql.tutornet-infra.svc.cluster.local:5432
```

Example:

```text
profile-service
    |
    +--> profile database
```

The project must not introduce a single shared application database for all
microservices.

## Redis

Redis is shared infrastructure.

Standard endpoint:

```text
redis.tutornet-infra.svc.cluster.local:6379
```

Redis is optional for individual services. A service only enables Redis when
its requirements need caching, session support, or another justified Redis
use case.

## Kafka

Kafka is shared messaging infrastructure.

Standard bootstrap endpoint:

```text
kafka.tutornet-infra.svc.cluster.local:9092
```

Kafka is optional per service.

Services that require asynchronous messaging may enable Kafka and their
corresponding producer/consumer or outbox functionality.

## MinIO

MinIO provides shared S3-compatible object storage.

Application endpoint:

```text
http://minio.tutornet-infra.svc.cluster.local:9000
```

The MinIO console port is an infrastructure administration endpoint and is
not used as the application object-storage endpoint.

Buckets should be logically separated by service where appropriate.

## Identity Service

Identity Service is a business microservice, not shared infrastructure.

It belongs in:

```text
tutornet-staging
```

Expected Kubernetes endpoint:

```text
http://identity-service.tutornet-staging.svc.cluster.local:8080
```

Other business services must communicate with Identity Service through its
Kubernetes Service rather than through localhost or a hard-coded IP address.

## Service discovery

Kubernetes Service DNS is the standard service-discovery mechanism.

Do not hard-code:

- ClusterIP addresses
- node IP addresses
- localhost
- host-machine addresses

Use Kubernetes Service names and namespaces instead.

## Port convention

Infrastructure ports retain their technology-specific ports:

```text
PostgreSQL : 5432
Redis      : 6379
Kafka      : 9092
MinIO      : 9000
```

Business HTTP microservices use:

```text
containerPort: 8080
Service port: 8080
```

See `PORT-CONVENTION.md` for the complete application port convention.

## Security

Credentials must not be committed to Git.

Kubernetes workloads should consume credentials through Secret references or
an approved secrets-management mechanism.

Infrastructure access must follow least-privilege principles.

## Storage

PostgreSQL, Kafka, and MinIO are stateful infrastructure components.

Their Kubernetes deployment must use persistent storage.

Redis persistence requirements must be decided according to its actual
role in the system rather than assumed from the existence of Redis itself.

## Ownership boundary

The infrastructure layer provides shared platform capabilities.

Business services remain responsible for their own:

- application code
- Kubernetes Deployment
- Kubernetes Service
- configuration
- database schema and migrations
- service-specific storage requirements

A shared infrastructure component must not become a shared application
data-access layer.

## Current status

The Kubernetes repository currently contains the cluster namespace foundation
and the Profile Service deployment base.

Infrastructure runtime resources have not yet been deployed.

The next implementation step is to define the deployment mechanism for each
stateful infrastructure component before creating their Kubernetes manifests.
