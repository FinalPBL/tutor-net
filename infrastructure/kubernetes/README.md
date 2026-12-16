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

## Staging delivery ownership

Git manifests are the authoritative desired state. Staging changes must be
reviewed through pull requests and deployed only by an owner-approved GitHub
Actions deployment workflow. Unmanaged direct `kubectl` changes are not the
release path.

The repository currently has source-validation and build workflows, but no
AWS/K3s staging deployment workflow or configured short-lived AWS deployment
authentication. The deployment path, protected environment approval, exact
resource allowlist, and rollback receipt must be implemented and reviewed
before a workflow can mutate the cluster. Do not add long-lived AWS keys.

Argo CD is not installed on the staging cluster. The `awsr-demo/gitops`
Application manifests are inactive source artifacts and do not establish live
ownership. Do not install Argo CD or Flux as part of this delivery path.

The `awsr-demo/activation` root is a migration composition and includes
stateful and shared resources. A deployment workflow must use an explicit
stateless release composition and must not apply or prune databases, PVCs,
quotas, namespaces, or other protected resources as a side effect.

### Worker-placement rollout gate

The activation overlay is not rollout-ready until an owner-approved deployment
operator has verified quota headroom and selected a rollout sequence. In the
read-only staging capture at 2026-12-17 05:40 ICT, `tutornet-staging` was at
8/8 pods, with memory requests and limits and ephemeral-storage limits also at
their hard quotas. Review uses `maxSurge: 1` and `maxUnavailable: 0`, so even
that single Deployment needs a ninth pod. The other enabled single-replica
staging Deployments use the Kubernetes rolling-update default and may surge as
well; syncing all changed Deployments together can require up to 16 staging
pods. Do not sync this overlay while the measured quota remains saturated.

For a strictly serialized, one-Deployment-at-a-time rollout, the source
requests and live LimitRange imply a lower bound of 9 pods, 900m CPU requests,
6.75 CPU limits, 3456Mi memory requests, 6912Mi memory limits, 1152Mi
ephemeral-storage requests, and 9Gi ephemeral-storage limits. This lower bound
does not cover overlapping rollouts or extra sidecars. Confirm live usage and
owner-approved quota before each rollout. A no-surge strategy would trade
availability for quota headroom and requires a separate reviewed change and
explicit outage approval; this composition does not implement that alternative.

The repository must not contain actual credentials or other sensitive secrets.

## Security rules

- Never commit plaintext secrets.
- Use Kubernetes Secret references or an approved secrets-management solution.
- Apply least-privilege RBAC.
- Define resource requests and limits for workloads where appropriate.
- Use immutable image references where practical.
- Keep Kubernetes manifests reviewable through pull requests.

## Current state

The checked-in Kubernetes foundation currently provides:

- tutornet-infra namespace.
- tutornet-staging namespace.
- Staging LimitRange.
- Staging ResourceQuota.
- Kustomize compositions for staging workloads, Gateway/Web, stateful services,
  edge resources, and activation overlays.

The `awsr-demo/activation` overlay renders application Deployment resources,
but several services remain disabled or blocked by image, configuration,
dependency, quota, and ownership gates. The overlay is intentionally not wired
to a live reconciler or deployment workflow.

Before production-like staging releases, reconcile live resource ownership and
quota, then enable only reviewed immutable image/configuration revisions via
the protected deployment workflow.
