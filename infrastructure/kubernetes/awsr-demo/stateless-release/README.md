# Stateless release review composition

Render with:

```sh
kubectl kustomize infrastructure/kubernetes/awsr-demo/stateless-release
```

This is a source review composition for the named 13 staging and two gateway
Deployments. It deliberately contains complete candidate templates and source
image pins, which may differ from live images and runtime configuration.
Do not apply the complete root to existing objects.

S102 is the single execution operator. Existing Services, ConfigMaps, Secrets,
ServiceAccounts, policies and stateful dependencies retain their existing owners.
No Argo Application or prune operation is introduced. Coordinate incumbent writers
before S102 takes the approved fields on each existing Deployment.

First eligible wave is Identity, Feed, Social Content, Profile, Skill, API Gateway
and Web, individually after S221 supplies an accepted source-matched ECR digest.
Messaging, Search, Subscription, Scheduling and Social Graph retain zero replicas.
An absent object or zero-replica target requires its separate activation decision.
The root inventory alone never authorizes activation.

For each selected existing target, review a separate preparation JSON Patch against
its fresh live snapshot. Test UID, resourceVersion and generation before changing
only strategy and approved placement fields. Preserve existing node selectors and
unrelated affinity terms. Required worker hostname affinity restricts scheduling
to tutornet-k3s-worker-1 and tutornet-k3s-worker-2. Preferred anti-affinity and
ScheduleAnyway spread offer best-effort balancing.
Set maxSurge=1 and maxUnavailable=0. Preparation itself rolls the pod template:
serialize it, verify readiness, digest, worker placement and business smoke,
and record the resulting generation before a separate guarded image-only update.
If preparation fails, restore only its changed fields using guarded reverse
patches. Keep the captured previous immutable image as the image rollback anchor.

The image-only runner must test UID, generation, container name/index, replicas,
current digest and resourceVersion. On failure it may make one guarded reverse
image patch, then verify observed generation, ready/available counts, Pod imageID
and service business smoke. Stop on drift or an ambiguous write.
PR #284 currently limits services and namespaces; its owner must review any
extension for this inventory, including Gateway's container name gateway.

At the conservative source sizes, thirteen staging replicas plus one serialized
surge request 1400m CPU, 5376Mi memory and 1792Mi effective ephemeral storage,
and limit 10.5 CPU, 10752Mi memory and 14Gi ephemeral storage, using the existing
128Mi/1Gi per-container ephemeral defaults. Confirm live LimitRange and any
sidecars/init containers before execution. The approved staging quota is 24 pods,
1600m/6Gi/2Gi requests and 11CPU/12Gi/16Gi limits. Serial execution is required:
thirteen overlapping surges would need 26 pods. Gateway/Web use a separate
namespace and require their own measured surge capacity.
CPU limits exceed physical worker CPU; runtime throttling and per-node memory
headroom remain health gates. Additional workloads need a new calculation.

Worker credential-provider pull verification is recorded separately. It does not
establish service configuration, Firebase, Elasticsearch or Neo4j readiness.
Preserve MinIO at zero and all existing stateful resources and PVCs.

For K3s API 1.35 use embedded k3s kubectl 1.35, or a verified client in 1.34–1.36.
See https://kubernetes.io/releases/version-skew-policy/.

The Deployment-only snapshots were extracted from the activation render at
cbd7b11b47a09f795da88c6f3307f05fdc08f899. Future source/template/image updates
must explicitly reconcile these snapshots; this directory is never an automatic
mirror or an additional live reconciler.
