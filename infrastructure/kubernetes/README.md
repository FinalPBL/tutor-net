# infrastructure/kubernetes/

Kubernetes manifests and GitOps resources for TutorNET.

## Purpose

This directory contains the Kubernetes resources used to deploy TutorNET
to Kubernetes environments.

The repository follows a GitOps-oriented structure:

- Cluster foundation is managed separately from application workloads.
- Shared infrastructure is separated from business microservices.
- Environment-specific configuration is kept under `environments/`.
- Kustomize is used to compose Kubernetes resources.
- Argo CD is the intended CD controller for synchronizing Git state to the cluster.

## Structure
```
kubernetes/
├── cluster/
│   └── namespaces/
│       ├── kustomization.yaml
│       ├── tutornet-infra.yaml
│       └── tutornet-staging.yaml
│
├── infrastructure/
│   └── <shared infrastructure resources>
│
├── services/
│   └── <microservice Kubernetes resources>
│
└── environments/
    └── staging/
        ├── kustomization.yaml
        └── resource-policy.yaml
```

## Cluster namespaces

### tutornet-infra

Reserved for shared infrastructure components used by TutorNET.

Examples may include:

- PostgreSQL
- Redis
- Kafka
- MinIO
- Other shared platform infrastructure

Infrastructure is not placed directly into individual business-service namespaces
unless there is a documented architectural reason to do so.

### tutornet-staging

Namespace for TutorNET application workloads in the staging environment.

Business microservices such as profile-service and skill-service are expected
to run in this namespace unless a service requires a documented isolation boundary.

## Resource policies

The staging environment currently defines:

- LimitRange for default container resource requests and limits.
- ResourceQuota for namespace-level resource consumption.

These policies prevent individual workloads from consuming unlimited cluster
resources and provide predictable defaults for workloads that do not explicitly
define resource requests or limits.

## Kustomize

Kustomize is used to compose Kubernetes resources without requiring templated YAML.

Cluster foundation:

cluster/namespaces/

Staging environment:

environments/staging/

Service-specific Kubernetes resources will be introduced under:

services/<service-name>/

Environment overlays can then compose the required services and infrastructure
for a particular environment.

## GitOps

Kubernetes manifests are maintained in Git as the desired state.

The intended deployment flow is:

Developer
   |
   v
Git commit / Pull Request
   |
   v
GitHub Actions
   |
   v
Build + Test + Security Scan
   |
   v
GHCR image
   |
   v
GitOps Kubernetes manifests
   |
   v
Argo CD
   |
   v
Kubernetes cluster

Argo CD is responsible for synchronizing the desired state stored in Git with
the Kubernetes cluster.

The repository must not contain actual credentials or other sensitive secrets.

## Security rules

- Never commit plaintext secrets.
- Use Kubernetes Secret references or an approved secrets-management solution.
- Apply least-privilege RBAC.
- Define resource requests and limits for workloads where appropriate.
- Use immutable image references where practical.
- Keep Kubernetes manifests reviewable through pull requests.

## Current state

The Kubernetes foundation currently provides:

- tutornet-infra namespace.
- tutornet-staging namespace.
- Staging LimitRange.
- Staging ResourceQuota.
- Kustomize composition for the namespace and staging resources.

Application service deployments have not yet been added.

The next stage is to establish a reusable Kubernetes base for individual
microservices before adding service-specific deployments.
