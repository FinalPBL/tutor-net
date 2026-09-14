# gateway/

This directory owns the **deployable API Gateway** edge component for TutorNET.

The API Gateway is the single entry point that sits in front of all backend microservices.

**STATUS: NOT YET IMPLEMENTED**

---

## What Lives Here

```
gateway/
└── api-gateway/         ← deployable edge component (to be created)
```

The `api-gateway/` subdirectory will contain a Spring-based (or equivalent) edge
component, instantiated from `templates/spring-api-gateway-template/` when that
template is ready.

---

## Gateway Responsibilities

| Responsibility | In Gateway? |
|---|---|
| Routing requests to downstream services | ✅ YES |
| Edge token validation | ✅ YES |
| CORS at the boundary | ✅ YES |
| Rate limiting | ✅ YES |
| Distributed trace / correlation header injection | ✅ YES |
| Observability (access logs, metrics) | ✅ YES |
| Token relay to downstream where justified | ✅ YES |
| DDD business aggregates | ❌ NO |
| Service-owned business database | ❌ NO |
| JPA business repositories | ❌ NO |
| Business Flyway migrations | ❌ NO |
| Transactional Outbox (by default) | ❌ NO |
| Inbox (by default) | ❌ NO |
| Business transactions | ❌ NO |

---

## What the Gateway Is NOT

The API Gateway is **not** a business service.

- It does not own domain entities.
- It does not enforce business rules (those belong inside each service).
- It is not the same as the backend microservice template.
- It is not an Identity service (token issuance belongs to the Identity service).

---

## Relationship to Templates

```
templates/spring-api-gateway-template/  ← blueprint (PLANNED)
            |
            | instantiate when ready
            v
gateway/api-gateway/                    ← deployable edge component
```

---

## Next Steps

1. Complete the architecture ADR for gateway technology selection.
2. Implement `templates/spring-api-gateway-template/`.
3. Instantiate `gateway/api-gateway/` from that template.
4. Wire routing to each deployed service.

Do not implement the gateway prematurely without a complete architecture decision.
