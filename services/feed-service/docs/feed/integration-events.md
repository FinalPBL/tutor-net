# Feed integration events

Feed subscribes to the topic names configured in `application.yml` and uses the shared event
envelope. Every consumed envelope must include `eventId`, `eventType`, `eventVersion`,
`occurredAt`, and an object `payload`. Kafka messages use the platform's at-least-once delivery;
Feed records each known event in the platform Inbox in the same PostgreSQL transaction as its
projection update.

| Producer topic | Event types used by Feed | Projection effect |
| --- | --- | --- |
| `social-content.events` | `social-content.post.created.v1`, `updated.v1`, `moderated.v1`, `deleted.v1`, `engagement-updated.v1` | Upsert card snapshot, map status, refresh Like/Comment counts |
| `marketplace.events.v1` | `marketplace.opportunity.created`, `updated`, `offer.accepted`, `opportunity.cancelled` | Upsert opportunity card; hide it after close/cancel |
| `social-graph.events.v1` | `social-graph.follow.created.v1`, `follow.deleted.v1` | Upsert/delete local follow row |
| `profile.events.v1` | `profile.changed` | Refresh author name/avatar snapshots on current cards |
| `skill.events` | `skill.subject.created/updated`, `skill.grade.created/updated` | Refresh subject/grade labels in matching opportunity cards |

The exact payload definitions live in [`contracts/events`](../../../../contracts/events/README.md).
The Social Graph service is not instantiated in this repository yet; Feed's listener and contract
are ready for that publisher. Until it is deployed and publishes its events, all authors rank in
the non-followed bucket.

The Marketplace producer emits opportunity create/update snapshots to its transactional outbox.
The Social Content producer emits engagement snapshots after Like and active Comment count
changes. Profile emits additive `displayName`, `avatarUrl`, and `updatedAt` fields on profile
changes. Skill catalogue events carry the current subject/grade name used on cards.
