# infrastructure/compose/

Docker Compose stacks for local development and CI integration environments.

## Purpose

This directory holds **shared infrastructure stacks** used across multiple TutorNET
services during local development and integration testing.

Individual services manage their own single-service `compose.yaml` inside their
own directory (`services/<service-name>/compose.yaml`).

## Planned Stacks

| Stack | Purpose | Status |
|---|---|---|
| `postgresql.yaml` | Shared PostgreSQL instance (dev only) | Not yet created |
| `kafka.yaml` | Kafka + Zookeeper | Not yet created |
| `redis.yaml` | Redis | Not yet created |
| `elasticsearch.yaml` | Elasticsearch | Not yet created |
| `neo4j.yaml` | Neo4j | Not yet created |
| `observability.yaml` | OTel Collector + Prometheus + Grafana | Not yet created |

## Important Constraints

- Shared compose stacks are **development convenience only**
- In production, each service has an independently deployed database
- Never commit actual secrets — use `.env.local` (gitignored) pattern
- Only create a stack when it is actually needed by a running service

## Operator acceptance checklist

Use this checklist to decide whether the local demo is ready to proceed to a separately authorized AWS rollout. Record the exact Compose source revision and command used with the result; do not infer that a stack is reproducible from container health alone.

- [ ] The Compose manifest and required configuration are present in the candidate revision, secrets remain local, and the run's source revision is recorded.
- [ ] All intended application and stateful dependency containers start and become ready. Record the health count, but treat it only as startup evidence (a reported `26/26` is not end-to-end acceptance).
- [ ] Call required APIs through the Gateway from outside the service network and verify the returned data and authorization behavior.
- [ ] Use the FE for the applicable user journeys and verify its requests reach the Gateway and produce the expected real backend changes/results.
- [ ] Verify registration, email verification and login with verified accounts; do not bypass verification. Current recorded local status is 1 of 3 accounts verified, so multi-account authenticated journeys remain pending.
- [ ] Verify the required service-to-service flows and API-created fixture cleanup.
- [ ] Verify actual E5/Qwen inference and embedding/vector behavior; mocked or deterministic fallback results do not count as model acceptance.
- [ ] Verify the configured Firebase/Firestore, FCM or Web Push journeys with real delivery evidence; configuration flags or successful startup alone do not count.
- [ ] Record unresolved errors and unavailable flows. Mark local acceptance only after all required journeys pass and local blockers are resolved.

Do not make new ECR publications or AWS writes/deployments before local acceptance. A local pass does not authorize cloud actions or waive the IAM/SCP, cost, backup, data-protection, rollback, image-provenance and live-verification gates in [`docs/operations/AWSR-PREACTIVATION-BLOCKERS.md`](../../docs/operations/AWSR-PREACTIVATION-BLOCKERS.md). Existing AWS deployments and state are preserved.
