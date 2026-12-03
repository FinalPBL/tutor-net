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

Integration event contracts are published by Identity, Marketplace, and Skill services.
Each producer writes its envelope to its own transactional outbox; Kafka delivery is
at-least-once and consumers must deduplicate by `eventId`.

## Skill events

[skill-service/](skill-service/README.md) documents Skill's versioned catalogue and tutor
capability events on `skill.events`.

## Marketplace events

[marketplace-service/](marketplace-service/README.md): offer created/accepted/rejected and request cancelled, on
`marketplace.events.v1`. Consumed by Notification (planned).

## Identity events

[identity-service/](identity-service/README.md): `identity.user.created` v1 on
`identity.user-events.v1`, keyed by `userId`, with Profile as the current consumer.

Profile's local proposal documents are not canonical cross-service contracts; new shared
events belong under this directory and must name their producer, topic, key, version, and
consumer responsibilities explicitly.

## Profile events (proposed)

[profile-service/](profile-service/README.md) proposes `profile.tutor.verification.decided`, which Identity
consumes to grant or revoke the TUTOR role. Profile has not implemented it yet.
