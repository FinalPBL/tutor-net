# docs/adr/

Architecture Decision Records for TutorNET.

## Format

Each ADR is a Markdown file named:

    ADR-NNNN-<short-title>.md

## Template

```markdown
# ADR-NNNN: <Title>

## Date
YYYY-MM-DD

## Status
Proposed | Accepted | Superseded by ADR-XXXX

## Context
What situation requires a decision?

## Decision
What was decided?

## Consequences
What are the trade-offs? What becomes easier or harder?
```

## Required ADRs (pending)

- Gateway technology selection (Spring Cloud Gateway vs. other)
- Message broker selection (Kafka topology)
- Service discovery strategy (Kubernetes DNS vs. Eureka — Kubernetes DNS preferred)
- Event schema format (JSON Schema vs. Avro)
- New template creation justification (when required)

## Current State

- [Profile template conversion](0001-profile-template-conversion.md).
- [VM3 stateful runtime ownership](0002-vm3-stateful-runtime-ownership.md) — proposed; no live deployment authorization.
- [Identity first-party authentication](0002-identity-first-party-authentication.md).
- [Identity account management and Profile access](0003-identity-account-management-and-profile-access.md).
- [Identity security and email delivery](0004-identity-security-and-delivery-hardening.md).
- [Internal gRPC communication and versioned protobuf contracts](0005-internal-grpc-communication.md) — proposed; owner approval required before operational acceptance.

- [Identity email-first registration](0006-identity-email-first-registration.md) — accepted for implementation; breaking HTTP contract v2.
