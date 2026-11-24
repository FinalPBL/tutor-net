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
new account creation (LOCAL: token-proven registration completion; Google: first login).
An email-only registration request creates no user and emits no event. Delivery is at-least-once; `eventId` is stable across outbox retries and
consumers must be idempotent. Completing an eligible legacy unverified account preserves userId and emits no second created event.

The producer is disabled by default. Enable both `IDENTITY_PROVISIONING_ENABLED=true` and
`OUTBOX_ENABLED=true` before using Kafka publication.
