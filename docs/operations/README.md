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

Operational documentation will be added as the platform matures.
