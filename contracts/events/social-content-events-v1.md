# Social Content Events v1

Topic: `social-content.events.v1`

Delivery: transactional outbox, at least once. Feed consumers deduplicate by `eventId` and tolerate replay.

All events use the platform `EventEnvelope` (`eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, trace/correlation/causation IDs, `payload`).

| Event | Payload | Feed action |
| --- | --- | --- |
| `PostCreated` | `postId`, `authorUserId`, `content`, `imageObjectKey`, `status`, `createdAt`, `updatedAt` | Add or replace post item |
| `PostUpdated` | Same post snapshot | Replace post item |
| `PostHidden` | `postId`, `authorUserId`, `status`, `updatedAt` | Remove from visible feed |
| `PostDeleted` | `postId`, `authorUserId`, `deletedAt` | Remove post item |

Kafka key is `postId`. Events are inserted in the same PostgreSQL transaction as their corresponding Post mutation. Comment and Like events are not part of v1.
