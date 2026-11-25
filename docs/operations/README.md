# docs/operations/

Operational documentation for TutorNET.

## Contents

- Local development environment setup
- Docker Compose environment guide
- Kubernetes deployment guide (when ready)
- Service health check runbooks
- Troubleshooting guides
- Release process documentation

## Local Development

For local development of individual services, each service directory contains
a `compose.yaml` that spins up its required infrastructure (PostgreSQL, Redis, etc.).

For multi-service local development, infrastructure stacks live in:
`infrastructure/compose/`

## Current State

[VM3 Phase 1 inventory and gaps](vm3/inventory-evidence.md),
[external service contracts](vm3/external-services-contract.md),
[backup and recovery](vm3/backup-restore-runbook.md), and
[Phase 2 handoff](vm3/phase2-handoff.md) are source-only plans; no runtime
verification or deployment is implied.
