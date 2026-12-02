# Marketplace service events

The Marketplace service publishes version 1 events to `marketplace.events.v1` (override:
`marketplace.events-topic`). The Kafka key is always `opportunityId`, preserving the
business ordering of all events for one opportunity in one partition.

The producer is `marketplace-service`. Each record uses the shared envelope with
`eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, optional `traceId`,
`correlationId`, `causationId`, and `payload`. The versioned JSON Schemas in this folder
are authoritative and allow unknown payload fields for additive compatibility.

| Event | Transactional point | Payload | Key |
|---|---|---|---|
| `marketplace.offer.created` | offer saved | `opportunityId`, `offerId`, `learnerUserId`, `tutorUserId` | `opportunityId` |
| `marketplace.offer.accepted` | chosen offer and relationship saved | the four fields above plus `relationshipId` | `opportunityId` |
| `marketplace.offer.rejected` | pending offer rejected | the four fields above plus `reason` | `opportunityId` |
| `marketplace.opportunity.cancelled` | opportunity cancelled | `opportunityId`, `learnerUserId` | `opportunityId` |
| `marketplace.opportunity.created` | opportunity saved | full snapshot (below) | `opportunityId` |
| `marketplace.opportunity.updated` | edited opportunity saved | full snapshot (below) | `opportunityId` |

Opportunity snapshot (created/updated): always `opportunityId`, `learnerUserId`, `status`,
`subjectId`, `gradeId`, `title`, `teachingMode` (`ONLINE`/`OFFLINE`/`BOTH`), `feeNegotiable`,
`createdAt`, `updatedAt`; when set, `description`, `province`, `district`, `onlinePlatform`,
`sessionsPerWeek`, `feeAmount`, `feeUnit`. Absent values are omitted, never `null`. Consumers
must not expect names (subject, grade, author): Marketplace stores ids only. Closing and
cancelling are not repeated as `updated`; use `offer.accepted` and `opportunity.cancelled`.

Acceptance emits `offer.rejected(OTHER_OFFER_ACCEPTED)` for each other pending offer
before `offer.accepted`. Cancellation emits one `offer.rejected(REQUEST_CANCELLED)` per
pending offer before `opportunity.cancelled`. Learner rejection emits
`REJECTED_BY_LEARNER`. These mutations and outbox insertions share one transaction, so a
rollback publishes none of them.

Delivery is at-least-once. Consumers must deduplicate by `eventId`, tolerate replay,
ignore unknown optional fields, and implement their own retry/dead-letter policy.
Known consumers: Notification (offer events) and Feed (opportunity created/updated,
offer.accepted, opportunity.cancelled). Search does not read this topic; it expects a separate
`search.opportunity.v1` snapshot that Marketplace does not publish yet. A breaking payload change requires a new event
version; do not silently change the topic, type, key, required fields, or reason enum.
Kafka is disabled by default (`KAFKA_ENABLED=false`) while the outbox remains enabled
(`OUTBOX_ENABLED=true`).

Schemas: `marketplace.offer.created.v1.json`, `marketplace.offer.accepted.v1.json`,
`marketplace.offer.rejected.v1.json`, `marketplace.opportunity.cancelled.v1.json`,
`marketplace.opportunity.created.v1.json`, and `marketplace.opportunity.updated.v1.json`.
