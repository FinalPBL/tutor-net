# TutorNet Kubernetes Network Zones

TutorNet currently runs on a single-node K3s cluster.

The cluster does not use physical per-service subnets. Network isolation is
implemented with Kubernetes namespaces and NetworkPolicies.

## Zones

| Zone | Namespace | Responsibility |
|---|---|---|
| Edge | ingress | Traefik ingress controller |
| Management | argocd | Argo CD GitOps controller |
| Management | observability | Metrics, logs, dashboards and alerting |
| Application | tutornet-dev | Development workloads |
| Application | tutornet-staging | Staging gateway and business services |
| Application | tutornet-prod | Production gateway and business services |
| Infrastructure/Data | tutornet-infra | PostgreSQL, PgBouncer and shared stateful infrastructure |

HAProxy belongs to the host edge layer and runs outside Kubernetes.

## Current isolation model

Application namespaces accept ingress from:

- their own namespace
- the Kubernetes ingress namespace

The infrastructure namespace uses default-deny ingress.

Infrastructure services must define explicit allow policies.

Examples:

staging -> PgBouncer -> PostgreSQL

Future infrastructure such as Redis, Kafka and backup workloads must add
service-specific NetworkPolicies instead of opening the entire infrastructure
namespace.

## Physical subnet separation

Physical Edge/App/Data/Management subnet separation is deferred until TutorNet
moves to a multi-VM or multi-node topology.

The existing K3s pod/service networks must not be changed in-place merely to
simulate per-service subnets.
