# Spring API Gateway Template

**STATUS: RESERVED / NO DUPLICATE APPLICATION**

The purpose-built [Gateway implementation](../../gateway/api-gateway/README.md) is now the executable reference under the accepted [ADR](../../docs/adr/0002-spring-cloud-api-gateway.md). Extract a reusable template only when another Gateway needs it; never clone the backend template. The original planning notes follow.

This template is reserved for a future edge gateway component.
It requires a separate architecture and design Goal before implementation.

---

## What This Template Will Provide

When implemented, this template will serve as a foundation for the TutorNET API Gateway —
the single edge entry point that sits in front of all backend microservices.

### Intended Gateway Responsibilities

A gateway edge component is responsible for cross-cutting **edge concerns**:

- **Routing** — forwarding requests to the appropriate downstream service
- **Edge authentication integration** — validating inbound tokens at the boundary
- **CORS** — managing cross-origin resource sharing at a single point
- **Rate limiting** — protecting backend services from overload
- **Request/correlation propagation** — injecting trace IDs and correlation headers
- **Observability** — distributed tracing, metrics, structured access logs
- **Token relay** — forwarding a downstream token where justified

### Gateway is NOT responsible for:

- DDD business aggregates
- Service-owned business databases
- JPA business repositories
- Business Flyway migrations
- Transactional Outbox (by default)
- Inbox (by default)
- Business transactions

---

## Why Not Clone the Backend Microservice Template?

The backend microservice template (`spring-backend-microservice-template`) is designed for
**business services** with:

- Clean Architecture (domain / application / adapter)
- JPA persistence
- Service-owned Flyway migrations
- Optional Outbox/Inbox for reliable event publishing

A gateway is a **routing and edge-policy component**, not a domain service.
Cloning the full backend template and stripping out domain concerns produces
unnecessary complexity. The gateway template will be purpose-built.

---

## Next Steps

1. Create an ADR under `docs/adr/` defining gateway technology choices
   (e.g. Spring Cloud Gateway, custom Spring WebFlux, or off-the-shelf gateway).
2. Define the authentication/token-validation contract with the Identity service.
3. Implement a minimal, buildable, testable gateway template.
4. Document capabilities as CORE vs OPTIONAL (similar to backend template).

Do not implement this template prematurely.
