# Contributing to TutorNET

This guide defines the mandatory developer workflow for TutorNET contributions.

---

## Before Creating a New Service

Do not create arbitrary service folder structures.
Always use the instantiation workflow:

### 1. Inspect the service boundary

Before writing a line of code:
- Read `docs/service-boundaries/` to understand data ownership
- Read `docs/architecture/` for platform-level context
- Read relevant ADRs in `docs/adr/`
- Confirm this capability belongs to a new service (not an existing one)
- Confirm no existing service already owns this domain

### 2. Instantiate from the golden template

```powershell
.\scripts\create-service.ps1 `
    -Name <service-name> `
    -Package com.tutornet.<context>
```

Use `-DryRun` to preview before executing.

### 3. Rename identity and package safely

The `create-service.ps1` script handles:
- Maven `artifactId` and `name`
- `spring.application.name` default value
- Java base package (`com.company.microservice` → your package)
- Main application class name

After the script, manually review:
- `pom.xml` `groupId` (update to `com.tutornet` if needed)
- Application `name` in `pom.xml`
- Any remaining template references

### 4. Select optional capabilities

Optional capabilities are **disabled by default**. Enable only what the service
architecture explicitly requires by adding to `application.yml`:

```yaml
platform:
  idempotency:
    enabled: true          # only if idempotent mutation endpoints are needed
  messaging:
    outbox:
      enabled: true        # only if at-least-once event publishing is required
    inbox:
      enabled: true        # only if de-duplicated event consumption is required
    kafka:
      enabled: true        # only if Kafka integration is required
  cache:
    enabled: true          # only if Redis cache is required
```

Do not enable capabilities by assumption.

### 5. Create service-owned business migrations

Business Flyway migrations belong **exclusively** to the service:

```
services/<service-name>/src/main/resources/db/migration/
├── core/                           ← platform infrastructure (from template, do not modify)
└── <context>/                      ← YOUR service-owned business migrations
    ├── V100__create_<entity>.sql
    └── V101__...
```

Do **not** add business tables to the golden template.

### 6. Implement domain / application / adapter layers

Follow Clean Architecture boundaries (enforced by ArchUnit):

```
domain               ← pure Java, no Spring/JPA/Kafka
application          ← use cases, ports (no infrastructure APIs)
adapter.in.web       ← REST controllers (thin, delegate to use cases)
adapter.out.persistence ← JPA implementations
platform             ← reusable technical infrastructure only
```

### 7. Add tests

- Unit tests for domain and application logic
- Integration tests (Testcontainers) for persistence and message publishing
- ArchUnit test inherited from template — do not weaken it
- JaCoCo minimum 60% instruction coverage — do not weaken it

### 8. Run deterministic verification

From the service directory:

```cmd
cd services\<service-name>
.\mvnw.cmd -U -B -ntp clean verify
```

Expected: `BUILD SUCCESS` with zero failures.

If Docker is unavailable, report Testcontainers as `NOT_RUN`.
Never claim a passing build without running the command.

---

## Working with the Golden Template

### The template MUST remain:
- ✅ Business-free (no TutorNET business entities)
- ✅ Buildable (`.\mvnw.cmd -U -B -ntp clean verify` passes)
- ✅ Testable (complete test suite included)

### The template MUST NOT contain:
- ❌ TutorNET business entities (Tutor, Learner, Opportunity, etc.)
- ❌ Business-specific Flyway migrations
- ❌ Business domain implementation
- ❌ Gateway routing configuration
- ❌ Production deployment configuration targeting TutorNET environments

### Verifying template integrity after changes:

```cmd
cd spring-backend-microservice-template
.\mvnw.cmd -U -B -ntp clean verify
git -C D:\tutor-net diff --check -- spring-backend-microservice-template
git -C D:\tutor-net status --short -- spring-backend-microservice-template
```

---

## Working with Contracts

- Add OpenAPI specs to `contracts/openapi/<service-name>/` when a stable API exists
- Add integration event schemas to `contracts/events/<service-name>/` when cross-service events are published
- Never add business logic to `contracts/`
- Version contracts when breaking changes are needed — write an ADR

---

## Architecture Decision Records

Significant decisions require an ADR in `docs/adr/ADR-NNNN-<title>.md`:
- New service template justification
- Gateway technology selection
- Message broker topology
- Cross-service interaction pattern changes
- Breaking contract changes

---

## Forbidden Patterns

Do not create without at least two concrete justified usages:
- `BaseController`, `BaseService`, `GenericRepository<T>`
- Generic CRUD engine
- Shared business domain JAR
- Shared JPA entities between services
- Cross-service database access

Do not create without an explicit architecture ADR:
- Eureka Server
- Config Server
- Saga Service
- Distributed Outbox Service
- Event Store Service
- CQRS infrastructure (Kafka-backed read/write stores, projection workers)
- BFF
- Authorization Server

---

## Commit and Push

- Do not commit without running `.\mvnw.cmd -U -B -ntp clean verify`
- Do not push directly to `main` or `master`
- Create a task branch: `task/<description>`
- Human review required before merge
