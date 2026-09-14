# templates/

This directory contains **golden source templates** — reusable, buildable, and testable
foundations that developers copy to instantiate new TutorNET services.

## Templates

| Directory | Role | Status |
|---|---|---|
| [`../spring-backend-microservice-template/`](../spring-backend-microservice-template/) | Golden backend microservice foundation | ✅ ACTIVE |
| [`spring-api-gateway-template/`](spring-api-gateway-template/) | Gateway edge-component foundation | 🔲 PLANNED |

> **Note — Physical Location During Transition**
>
> `spring-backend-microservice-template` is currently located at the repository root
> (`D:\tutor-net\spring-backend-microservice-template`) for IDE and tooling compatibility.
>
> **Logical role:** `templates/spring-backend-microservice-template` (golden backend template)
>
> **Physical move:** DEFERRED until `.idea/` project metadata and CI references are updated
> in a dedicated workspace-hygiene task.

---

## Golden Template Rules

### A golden template IS:
- **Buildable** — `.\mvnw.cmd -U -B -ntp clean verify` must always pass
- **Testable** — complete test suite included
- **Copyable** — designed to be instantiated into a new service directory

### A golden template is NOT:
- A TutorNET runtime service
- A production deployment target
- A Kubernetes workload
- An API Gateway implementation
- A business bounded context
- A service with its own production database

---

## Service Instantiation Flow

```
templates/spring-backend-microservice-template  (logical location)
spring-backend-microservice-template/           (current physical location)
            |
            | copy via scripts/create-service.ps1
            v
services/<new-service>/
```

After instantiation a service becomes fully **independent**.

Changes to the golden template later do **not** propagate to already-created services.
Do not introduce shared-domain coupling to keep service copies in sync.

---

## Adding a New Template

Before creating a new template type:

1. Identify at least **three distinct services** that cannot be reasonably instantiated from
   `spring-backend-microservice-template` using its optional capabilities.
2. Write an ADR under `docs/adr/` justifying the new template.
3. Implement the template with the same quality bar: buildable, testable, documented.
4. Do not create `kafka-worker-template`, `search-template`, `feed-template`, or similar
   without demonstrated repeated structural need that optional capabilities cannot satisfy.
