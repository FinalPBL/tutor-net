# contracts/events/

Integration event schemas and versioning contracts for TutorNET.

## Purpose

This directory holds the canonical schemas for events published across service boundaries.
When one service publishes an event and another service consumes it, the event contract
lives here as the shared source of truth.

## What Belongs Here

- Event schema definitions (JSON Schema, Avro, or Markdown-documented)
- Event versioning history
- Breaking-change documentation per event type
- Consumer/producer ownership mapping

## What Does NOT Belong Here

- Implementation code
- Kafka producer/consumer configurations
- Business logic

## Conventions

- One directory per publishing service: `events/<service-name>/`
- One file per event type: `<EventName>.json` or `<EventName>.avsc`
- Versions appended for breaking changes: `<EventName>.v2.json`

## Current State

No integration events are currently published across service boundaries.
Populate this directory when the first cross-service event contract is established.

## Marketplace events

[marketplace-service/](marketplace-service/README.md): offer created/accepted/rejected and request cancelled, on
`marketplace.events.v1`. Consumed by Notification (planned).

## Profile integration proposal

[Profile/Identity EventEnvelope proposal](../../services/profile-service/docs/profile/integration-contract.proposal.md) describes the implemented local producer/consumer contracts. Identity and Search team agreement is still pending. [ADR](../../docs/adr/0001-profile-template-conversion.md) records the breaking change from v2.
