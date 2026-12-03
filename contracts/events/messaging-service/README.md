# Messaging service events

The Messaging service publishes version 1 events to `messaging.events.v1` (override:
`messaging.events-topic`). The Kafka key is always `conversationId`, so the events of one chat stay
in order in one partition. The producer is `messaging-service`; each record uses the shared envelope
(`eventId`, `eventType`, `eventVersion`, `occurredAt`, `producer`, optional `traceId`,
`correlationId`, `causationId`, `payload`). The JSON Schema in this folder is authoritative.

| Event | Transactional point | Payload | Key |
|---|---|---|---|
| `messaging.message.sent` | the sender announced a message after writing it to Firestore (a repeated announce emits it again) | `conversationId`, `messageId`, `senderUserId`, `recipientUserId`, `sentAt` | `conversationId` |

The message **text is never included**: it lives only in Firestore. Consumers that need it (none today) must
read it with the member's own Firebase access.

Delivery is at-least-once. Consumers must deduplicate by `eventId` and tolerate replay. Known consumer:
Notification (one unread "new message" notification per conversation). The outbox is on by default
(`OUTBOX_ENABLED=true`); rows are published when Kafka is enabled (`KAFKA_ENABLED=true`).

Schema: `messaging.message.sent.v1.json`.
