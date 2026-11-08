# TutorNET

TutorNET is a focused social platform for tutors and learners, delivered as a
**microservices backend** built on Spring Boot / Java 21.

---

## Workspace at a Glance

```
tutor-net/
│
├── .dev-team/                               # DEV-TEAM harness evidence (root-anchored)
├── .github/                                 # CI workflow definitions
│
├── docs/                                    # System-level architecture documentation
│   ├── architecture/                        # Platform topology, cross-service patterns
│   ├── frontend/
│   ├── adr/                                 # Architecture Decision Records
│   ├── service-boundaries/                  # Bounded context maps, data ownership
│   └── operations/                          # Local dev, deployment, runbooks
│   
├── frontend/ 
│   
├── contracts/                               # Shared API contracts (documents, not code)
│   ├── openapi/                             # Published REST API specifications
│   └── events/                              # Integration event schemas and versioning
│
├── templates/                               # Golden source templates
│   ├── spring-api-gateway-template/         # Gateway template (PLANNED)
│   └── README.md
│
├── spring-backend-microservice-template/    # Golden backend template (currently at root)
│                                            # Logical: templates/spring-backend-microservice-template
│                                            # Physical move: DEFERRED (see below)
│
├── gateway/                                 # Deployable API Gateway edge component
│   └── README.md                            # (NOT YET IMPLEMENTED)
│
├── services/                                # Deployable business microservices
│   └── README.md                            # Service inventory + instantiation guide
│
├── infrastructure/                          # Deployment and environment infrastructure
│   ├── compose/                             # Docker Compose stacks (multi-service dev)
│   ├── kubernetes/                          # Kubernetes manifests
│   └── observability/                       # OTel, Prometheus, Grafana configuration
│
├── scripts/                                 # Workspace automation
│   ├── create-service.ps1                   # Instantiate a new service from the template
│   └── README.md
│
├── tooling/                                 # Development tooling (not product runtime)
│   └── README.md
│
├── tutor-net-harness-project-pack/          # DEV-TEAM AI harness project profile
│                                            # Should be installed outside the repo (see below)
│
├── AGENTS.md                                # Workspace AI governance rules
├── CONTRIBUTING.md                          # Developer workflow
└── README.md                                # This file
```

---

## What Is Runtime vs. Non-Runtime

| Component | Runtime? | Role |
|---|---|---|
| `services/<name>/` | ✅ YES | Deployable business microservice |
| `gateway/api-gateway/` | ✅ YES | Deployable edge component |
| `spring-backend-microservice-template/` | ❌ NO | Golden template — built, tested, never deployed |
| `templates/spring-api-gateway-template/` | ❌ NO | Planned gateway template — never deployed |
| `contracts/` | ❌ NO | Contract documents — no runtime code |
| `infrastructure/` | ⚙️ INFRA | Deployment/environment artifacts only |
| `docs/` | ❌ NO | Documentation only |
| `scripts/` | ⚙️ TOOLING | Developer automation only |
| `tooling/` | ❌ NO | Development tooling only |
| `tutor-net-harness-project-pack/` | ❌ NO | AI harness profile (should be external) |

---

## Where Things Live

| What | Where |
|---|---|
| Golden backend template | `spring-backend-microservice-template/` (root, move deferred) |
| All business services | `services/<service-name>/` |
| API Gateway | `gateway/api-gateway/` |
| Published API contracts | `contracts/openapi/` |
| Event schemas | `contracts/events/` |
| System architecture docs | `docs/architecture/` |
| Architecture decisions | `docs/adr/` |
| Deployment infrastructure | `infrastructure/` |

---

## How to Create a New Service

Use the instantiation script:

```powershell
.\scripts\create-service.ps1 `
    -Name profile-service `
    -Package com.tutornet.profile
```

On macOS/Linux without PowerShell: `./scripts/create-service.sh profile-service com.tutornet.profile`.

After creation:
1. Add service-owned business Flyway migrations
2. Implement domain / application / adapter layers
3. Enable optional capabilities only when required
4. Run `.\mvnw.cmd -U -B -ntp clean verify` from the service directory

See [`services/README.md`](services/README.md) for the full workflow.

---

## The Golden Template Rule

`spring-backend-microservice-template/` is a **buildable, testable, copyable** foundation.

It is **never deployed** as a TutorNET runtime service.
It is **never registered** in Kubernetes, the Gateway, or any service inventory.
It **must not** contain TutorNET business entities, business tables, or business logic.

Verify the template builds cleanly from its directory:
```cmd
cd spring-backend-microservice-template
.\mvnw.cmd -U -B -ntp clean verify
```

---

## Template Physical Location Note

`spring-backend-microservice-template/` is currently at the repository root for IDE
and tooling compatibility.

**Logical role:** `templates/spring-backend-microservice-template` (golden backend template)

**Physical move to `templates/`:** DEFERRED — requires updating `.idea/` project metadata
and template-internal `CONTRIBUTING.md` / `docs/testing/verification.md` git references.
This will be completed in a dedicated workspace-hygiene task.

---

## Technology Baseline

- Java 21 / Spring Boot 4.1
- PostgreSQL + Flyway + JPA/Hibernate
- Redis (security session support, optional cache)
- Kafka (optional, per service)
- OpenTelemetry / structured logging / metrics
- Kubernetes (production deployment target)
- Docker Compose (local development)

---

## What TutorNET Is Not Building

The following patterns are **explicitly excluded** unless justified by an ADR:

- Eureka Server (use Kubernetes DNS for service discovery)
- Config Server (use environment variables and Kubernetes ConfigMaps)
- Saga Service
- Outbox Service (each service owns its outbox if needed)
- CQRS Event Store
- BFF (Backend for Frontend)
- Authorization Server (use a purpose-built IdP)
- Separate service templates for Kafka workers, search, feed, notification
  (these are backend services with optional capabilities selected)

---

## Planned Service Inventory

| # | Service | Status |
|---|---|---|
| 01 | identity-service | Not yet instantiated |
| 02 | profile-service | Not yet instantiated |
| 03 | skill-service | Not yet instantiated |
| 04 | social-graph-service | Not yet instantiated |
| 05 | social-content-service | Not yet instantiated |
| 06 | marketplace-service | Not yet instantiated |
| 07 | scheduling-service | Not yet instantiated |
| 08 | messaging-service | Not yet instantiated |
| 09 | review-service | Not yet instantiated |
| 10 | notification-service | Not yet instantiated |
| 11 | subscription-service | Not yet instantiated |
| 12 | search-service | Not yet instantiated |
| 13 | feed-service | Not yet instantiated |

---

## AI Harness Project Pack

`tutor-net-harness-project-pack/` contains the DEV-TEAM AI harness project profile.

Per its own `README-APPLY.md`, it **should be installed outside the product repository**:

```
C:\Users\<you>\.ai-dev-stack\projects\tutor-net-backend
```

It is currently committed to the repository as a convenience.
A future workspace-hygiene task will relocate it externally.
