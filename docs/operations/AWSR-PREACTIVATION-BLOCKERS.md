# AWSR pre-activation blockers

This checklist is mandatory before enabling any AWSR workload or AWS resource. It is a source-safety gate, not runtime or deployment approval.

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
