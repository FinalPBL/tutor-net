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
