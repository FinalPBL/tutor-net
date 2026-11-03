# TutorNET Platform Foundation

This index records the verified state of the reusable backend foundation and the service repositories discovered for TutorNET. It is an inventory and adoption handoff, not a proposal to enable every capability or implement services.

## Current state

- The reusable baseline is the business-free [Spring backend template](../../spring-backend-microservice-template/README.md).
- The template source-backed inventory is in [capability-inventory.md](capability-inventory.md).
- GitHub service discovery, evidence limits, and a suggested analysis order are in [service-discovery.md](service-discovery.md).
- Independent verification and readiness findings are in [platform-audit.md](platform-audit.md).
- The committed baseline snapshot is recorded in [platform-baseline-manifest.md](platform-baseline-manifest.md).
- Local service instantiation is tracked in [services/README.md](../../services/README.md).

## Canonical implementation guidance

Prefer the template's existing documentation over duplicating capability details:

- [Capability map](../../spring-backend-microservice-template/docs/00-start-here/template-capability-map.md)
- [Security baseline](../../spring-backend-microservice-template/docs/security/security-baseline.md)
- [RFC 9457 errors](../../spring-backend-microservice-template/docs/api/problem-detail.md)
- [Outbound HTTP](../../spring-backend-microservice-template/docs/api/outbound-http.md)
- [REST idempotency](../../spring-backend-microservice-template/docs/api/idempotency.md)
- [Transactional outbox](../../spring-backend-microservice-template/docs/messaging/outbox.md)
- [Verification](../../spring-backend-microservice-template/docs/testing/verification.md)

## Boundaries

The template is a reusable technical foundation, not a deployable service. Business behavior belongs in instantiated services; do not enable optional capabilities without an explicit service decision. Treat remote repository contents and reported verification separately from the checked-out local worktree.
