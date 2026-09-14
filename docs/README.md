# TutorNET — System Architecture Documentation

This directory contains **system-level** documentation for the TutorNET platform.

This is distinct from template-level documentation:

| Documentation | Location | Purpose |
|---|---|---|
| System architecture | `docs/` (this directory) | How the entire TutorNET platform is architected |
| Template usage guide | `spring-backend-microservice-template/docs/` | How to create one backend service correctly |

Do not duplicate the template handbook here. Use cross-references instead.

---

## Structure

```
docs/
├── README.md              ← this file
├── architecture/          ← system-wide architecture decisions and diagrams
├── adr/                   ← Architecture Decision Records
├── service-boundaries/    ← bounded context maps, service responsibility definitions
└── operations/            ← deployment, runbooks, operational guides
```

---

## docs/architecture/

System-wide architectural context:
- Platform overview and technology choices
- Service topology diagrams
- Cross-service interaction patterns
- Data ownership model
- Security architecture

## docs/adr/

Architecture Decision Records following the format:

```
adr/
└── ADR-NNNN-<title>.md
```

Each ADR documents: **Context → Decision → Consequences**.

Decisions that must be captured as ADRs:
- Technology selection (database, message broker, gateway)
- Cross-service interaction patterns
- New template creation justification
- Gateway design
- Authentication strategy

## docs/service-boundaries/

Bounded context maps and service responsibility definitions:
- What data each service owns
- Which service is authoritative for each domain concept
- Service dependency graphs
- Integration event topology

## docs/operations/

Operational documentation:
- Local development environment setup
- Docker Compose environment guide
- Kubernetes deployment guide (when ready)
- Service health check runbooks
- Troubleshooting guides
