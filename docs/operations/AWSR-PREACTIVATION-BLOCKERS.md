# AWSR pre-activation blockers

This checklist is mandatory before enabling any AWSR workload or AWS resource. It is a source-safety gate, not runtime or deployment approval.

## Local Compose gate before new AWS writes

Complete and accept the reproducible local Docker Compose demo before making any **new ECR publication or AWS write/deployment**. This is an additional sequencing gate; it does not waive or replace any requirement below, grant cloud authorization, or require modifying existing AWS resources. Preserve existing AWS deployments and state. After local acceptance, all applicable IAM/SCP, cost, backup, rollback, provenance, security and live-verification approvals below still apply.

The current local receipt reports 26/26 container health checks passing, which is only partial evidence. Full authenticated Gateway/API/FE journeys, actual E5/Qwen and embedding/vector behavior, Firebase delivery and cross-service flows remain pending acceptance. Only 1 of 3 local test accounts is verified. The reported Compose run is not source-reconciled to current `dev`; current `dev` has no Compose manifest. Do not claim the local gate passed or start new AWS writes from the health count alone. Require a reproducible, revision-identified Compose candidate and recorded results for the operator checklist in [`infrastructure/compose/README.md`](../../infrastructure/compose/README.md).

## Do not activate

- Keep all AWSR application and stateful workload replicas at `0` until image provenance, UID contracts, TLS/SASL/mTLS, Secret delivery, probes and runtime integration are independently tested.
- Do not run Argo CD synchronization for AWSR Applications until an owner approves the pinned revision and all CRD/security checks pass.
- Do not add `automated` Argo synchronization, `prune: true`, or remove `Prune=false` protection from stateful resources without a separate reviewed change.
- Do not set Terraform `enabled=true`, `enable_public_ip=true`, or apply/destroy/refresh AWS infrastructure without explicit owner authorization.
- Do not replace the disabled Gateway gate or downgrade Profile-to-Identity HTTPS/mTLS expectations.

## Required evidence before activation

- Resolve or independently risk-accept the Trivy `configMap_with_secrets.rego` evaluation conflict. A zero exit code is not a Trivy PASS when Rego diagnostics are present.
- Re-run Checkov after the ServiceAccount-token correction and review all remaining digest, pull-policy, UID and Secret-environment findings against exact image/application contracts.
- Pin final runtime images by verified digest and prove non-root UID/GID, read-only-root compatibility and writable mount requirements.
- Validate Kafka KRaft TLS/SASL, PostgreSQL/PgBouncer TLS/authentication, Redis TLS, MinIO TLS and persistence with runtime tests.
- Verify Kustomize, strict Kubeconform with pinned vendor CRD schemas, secret scans and observability negative controls on the exact activation revision.
- Complete the post-merge R03 integration test in a fresh workspace only after both workstreams are merged into `dev`.

## Destructive-action guard

Never enable workloads, synchronize Argo CD, delete PVCs, or apply Terraform merely to satisfy a static scanner. Any exception requires a new reviewed change, owner approval, rollback plan and independent evidence.
