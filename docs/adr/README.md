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

No ADRs have been written yet. Create the first ADR when the first significant
architectural decision is made.

- [0004 — Identity security and email delivery](0004-identity-security-and-delivery-hardening.md)
