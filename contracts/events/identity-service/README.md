# Identity user events

## `identity.user.created` v1

Profile consumes this event from `identity.user-events.v1`. The Kafka record key is the string form
of `payload.userId`.

```json
{
  "eventId": "uuid",
  "eventType": "identity.user.created",
  "eventVersion": 1,
  "occurredAt": "2026-01-01T00:00:00Z",
  "producer": "identity-service",
  "traceId": "optional",
  "correlationId": "optional",
  "causationId": "optional uuid",
  "payload": { "userId": "uuid" }
}
```

The event is written to Identity's transactional outbox in the same PostgreSQL transaction as a
new registration. Delivery is at-least-once; `eventId` is stable across outbox retries and
consumers must be idempotent. Reclaiming an unverified email does not emit another created event.

The producer is disabled by default. Enable both `IDENTITY_PROVISIONING_ENABLED=true` and
`OUTBOX_ENABLED=true` before using Kafka publication.
