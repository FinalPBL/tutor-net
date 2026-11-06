# TutorNET Service Inventory

This directory will contain **deployable business microservices** — runtime services
that implement TutorNET's bounded contexts.

On `feat/identity-service`, only `identity-service` is included. Profile implementation
is maintained separately on `feat/profile-service`.

---

## How to Create a New Service

Use the service instantiation script:

```powershell
.\scripts\create-service.ps1 `
    -Name profile-service `
    -Package com.tutornet.profile
```

The script will:
1. Validate the service name
2. Ensure the target does not already exist
3. Copy the golden template from `spring-backend-microservice-template/`
4. Set the Maven `artifactId` to the service name
5. Set `spring.application.name` to the service name
6. Replace the Java base package from `com.company.microservice` to your package
7. Remove template-only metadata
8. Leave all optional capabilities **disabled** by default

After running the script, the developer:
- Adds the service-owned business Flyway migrations
- Implements domain / application / adapter layers
- Selects and enables optional capabilities as needed
- Adds tests and runs `.\mvnw.cmd -U -B -ntp clean verify`

---

## Planned TutorNET Service Inventory

Each service is **independently deployable** — it owns its own database schema,
Flyway migrations, and deployment configuration.

| # | Service | Bounded Context | Status |
|---|---|---|---|
| 01 | `identity-service` | Identity & Access | Implemented; see [service documentation](identity-service/README.md) |
| 02 | `profile-service` | Profile | Maintained on `feat/profile-service`; excluded from this branch |
| 03 | `skill-service` | Skill / Subject / Grade | 🔲 Not yet instantiated |
| 04 | `social-graph-service` | Social Graph | 🔲 Not yet instantiated |
| 05 | `social-content-service` | Social Content | 🔲 Not yet instantiated |
| 06 | `marketplace-service` | Tutoring Marketplace | 🔲 Not yet instantiated |
| 07 | `scheduling-service` | Scheduling & Session | 🔲 Not yet instantiated |
| 08 | `messaging-service` | Messaging | 🔲 Not yet instantiated |
| 09 | `review-service` | Review & Reputation | 🔲 Not yet instantiated |
| 10 | `notification-service` | Notification | 🔲 Not yet instantiated |
| 11 | `subscription-service` | Subscription & Entitlement | 🔲 Not yet instantiated |
| 12 | `search-service` | Search | 🔲 Not yet instantiated |
| 13 | `feed-service` | Feed | 🔲 Not yet instantiated |

---

## Service Anatomy After Instantiation

```
services/<service-name>/
├── src/
│   ├── main/
│   │   ├── java/com/tutornet/<context>/
│   │   │   ├── domain/
│   │   │   ├── application/
│   │   │   │   ├── port/in/
│   │   │   │   ├── port/out/
│   │   │   │   └── usecase/
│   │   │   ├── adapter/
│   │   │   │   ├── in/web/
│   │   │   │   └── out/persistence/
│   │   │   └── platform/         ← inherited from template
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/migration/
│   │           ├── core/         ← platform infrastructure (from template)
│   │           └── <context>/    ← service-owned business migrations
│   └── test/
├── pom.xml
├── mvnw / mvnw.cmd
├── Dockerfile
├── compose.yaml
└── README.md
```

---

## Business Database Ownership Rule

**Business Flyway migrations belong exclusively to the instantiated service.**

Examples:
- `services/profile-service/src/main/resources/db/migration/` owns Profile tables
- `services/identity-service/src/main/resources/db/migration/` owns Identity tables

The golden template (`spring-backend-microservice-template`) **MUST NOT** define:
- Profile table
- Tutor table
- User business table
- Opportunity table
- Session table
- or any other TutorNET business table

Optional platform capability migrations (idempotency, outbox, inbox) are managed
by each service's selected capability configuration.

---

## Optional Capabilities

Services select capabilities individually. None are mandatory:

| Capability | Property | Default |
|---|---|---|
| Idempotency | `platform.idempotency.enabled=true` | ❌ disabled |
| Transactional Outbox | `platform.messaging.outbox.enabled=true` | ❌ disabled |
| Inbox | `platform.messaging.inbox.enabled=true` | ❌ disabled |
| Cache (Redis) | `platform.cache.enabled=true` | ❌ disabled |
| Kafka | `platform.messaging.kafka.enabled=true` | ❌ disabled |

Enable only what the service's architecture explicitly requires.

---

## Rule: Do Not Create Service Folders Prematurely

Do not create `services/identity-service/`, `services/profile-service/`, etc. as empty
placeholder directories. Each service directory is created only by running
`scripts/create-service.ps1` when actual implementation begins.

This prevents stale scaffolding and enforces the instantiation workflow.
