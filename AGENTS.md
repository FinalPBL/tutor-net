# AGENTS.md — TutorNET Workspace AI Governance

This file defines **workspace-level** rules for AI coding agents operating in the
TutorNET monorepo.

These rules govern the **entire workspace**. They complement — and do not replace —
the template-local `spring-backend-microservice-template/AGENTS.md`, which remains
authoritative for code **inside** an instantiated backend service.

---

## MANDATORY FIRST STEP: IDENTIFY YOUR TARGET

Before any action, determine which workspace component owns the task:

| Component | Location | Description |
|---|---|---|
| **Golden template** | `spring-backend-microservice-template/` | Reusable technical foundation |
| **Business service** | `services/<name>/` | Deployable TutorNET microservice |
| **API Gateway** | `gateway/api-gateway/` | Edge routing component |
| **Contracts** | `contracts/` | API/event schema documents |
| **Infrastructure** | `infrastructure/` | Deployment artifacts |
| **System docs** | `docs/` | Architecture documentation |
| **Scripts** | `scripts/` | Developer automation |

If you cannot classify the task into one of these categories, **stop and ask**.
Do not write code until the target component is identified.

---

## HARD RULES (non-negotiable)

### Template Rules

- **Never place business code in `spring-backend-microservice-template/`.**
  Business entities (Tutor, Learner, Profile, Opportunity, etc.) do not belong there.
- **Never deploy `spring-backend-microservice-template/` as a runtime service.**
  It is built and tested — never deployed.
- **Never register the golden template** in Kubernetes manifests, Gateway routing,
  Docker Compose service stacks targeting production, or any deployment inventory.
- **Never modify the golden template** solely because one service needs a feature.
  A template change requires that it remains business-free and all tests pass.

### Service Rules

- **Never create `services/<name>/` manually.**
  Always use `scripts/create-service.ps1` (or `scripts/create-service.sh` on macOS/Linux).
- **Never put a business service's Flyway migrations in the golden template.**
  Migrations belong in `services/<name>/src/main/resources/db/migration/`.
- **Never share a database between two services.**
  Each service owns its schema exclusively.
- **Never import another service's JPA entities or persistence internals.**
  Cross-service interaction uses REST or integration events only.
- **Never enable optional capabilities by assumption.**
  Each capability (Outbox, Inbox, Idempotency, Cache, Kafka) is disabled by default
  and must be explicitly enabled per service.

### Gateway Rules

- **Never put business aggregates, JPA repositories, or business migrations**
  into the API Gateway.
- **Never clone the backend microservice template** into the gateway.
  The gateway template is a separate, purpose-built foundation.
- **Do not implement the gateway** without a completed architecture ADR.

### Cross-Service Rules

- **Never create shared domain JARs.**
  Services share contracts (OpenAPI, event schemas), not code.
- **Never add a service feature to all services** when only one service owns it.
- **Never introduce service discovery infrastructure** (Eureka, Config Server)
  without an ADR justifying why Kubernetes DNS is insufficient.

### Contracts Rules

- **Never put executable code in `contracts/`.**
  Contracts are documents: YAML/JSON/Markdown schemas and specifications.

### Infrastructure Rules

- **Never create Kubernetes manifests, Compose stacks, or Helm charts prematurely.**
  Infrastructure is created when a service is ready to deploy, not as scaffolding.
- **Never create infrastructure for all 13 services at once.**
  Create infrastructure incrementally as services are implemented.

### Documentation Rules

- **Never duplicate template documentation in `docs/`.**
  `docs/` contains system-level content; `spring-backend-microservice-template/docs/`
  contains service-level content. Use links, not copies.

---

## IMPLEMENTATION WORKFLOW FOR AI AGENTS

```
1. IDENTIFY → Which workspace component owns this task?
2. READ     → Relevant component README + docs before writing
3. SEARCH   → Does this capability already exist in the target component?
4. CLASSIFY → REUSE | EXTEND | COMPOSE | CREATE
5. PLAN     → Which files will change? Which layer/package?
6. CODE     → Minimum justified change in the correct component
7. TEST     → Add/update tests covering new behavior
8. VERIFY   → Run the build gate for the affected component
```

CREATE is the last option. REUSE is the first.

---

## FORBIDDEN ABSTRACTIONS (workspace level)

Do not create without demonstrated repeated need:
- `kafka-worker-template`
- `search-template`
- `feed-template`
- `notification-template`
- Generic Saga engine
- Generic Outbox Service
- Generic Inbox Service
- Shared business domain JAR
- `BaseService`, `BaseController`, `GenericRepository<T>`

---

## TEMPLATE VS. SERVICE DECISIONS

| Scenario | Correct Target |
|---|---|
| Need a new reusable platform capability | `spring-backend-microservice-template/` |
| Need a new business feature | `services/<service-name>/` |
| Need to expose a service's API to the outside world | `gateway/api-gateway/` |
| Need to document an event schema | `contracts/events/` |
| Need to document an API contract | `contracts/openapi/` |
| Need system-wide architecture docs | `docs/architecture/` |
| Need to record an architectural decision | `docs/adr/` |

When in doubt: stop, identify the owner, then proceed.

---

## AUTHORITY DELEGATION

This workspace-level AGENTS.md delegates implementation authority as follows:

- Code inside `spring-backend-microservice-template/`: follow
  `spring-backend-microservice-template/AGENTS.md` exclusively
- Code inside `services/<name>/`: follow the service's own AGENTS.md
  (inherited from the template at instantiation time)
- Gateway implementation: requires a separate architecture Goal + design
- Infrastructure: requires explicit human authorization per deployment target


# FRONTEND / BACKEND OWNERSHIP BOUNDARY

When the active task is a frontend task, AI MUST NOT modify backend source.

Frontend-owned paths:

- frontend/**
- docs/frontend/**

Conditionally writable:

- contracts/** ONLY when the task explicitly requests a contract change.

Backend-owned paths are READ-ONLY during frontend work:

- services/**
- gateway/**
- spring-backend-microservice-template/**
- templates/**
- infrastructure/**
- backend-related scripts and migrations

A frontend task MUST NOT:

- modify backend controllers
- modify backend DTOs
- modify backend entities
- modify backend database migrations
- modify backend service/use-case logic
- modify gateway routes
- enable backend capabilities
- change API responses merely to simplify frontend implementation

If the frontend requires data or behavior not available in the published contract:

DO NOT fix the backend automatically.

Report:

BACKEND_CONTRACT_GAP

with:

- required frontend behavior
- existing API behavior
- missing contract
- proposed backend change

Then stop that backend-related part until explicitly authorized.