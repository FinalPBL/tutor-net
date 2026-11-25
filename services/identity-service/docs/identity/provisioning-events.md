# Identity → Kafka → Profile provisioning

## `identity.user.created` v1

Profile consumes this event from `identity.user-events.v1`; the Kafka record key is the string form
of `payload.userId`.

```json
{
  "eventId": "uuid",
  "eventType": "identity.user.created",
  "eventVersion": 1,
  "occurredAt": "2026-01-01T00:00:00Z",
  "producer": "identity-service",
  "payload": { "userId": "uuid" }
}
```

Identity writes the event to the transactional outbox in the same PostgreSQL transaction as a
new registration. Delivery is at-least-once; `eventId` remains stable across retries and Profile
handles duplicate delivery idempotently. Reclaiming an unverified email does not emit another
created event.

## Communication matrix

| Stage | Current evidence and boundary |
|---|---|
| Identity transaction | `AuthenticationUseCase.register` is transaction-proxied and appends the event only for a new user. |
| Outbox row | Existing optional `OutboxService.enqueue` stores the serialized `EventEnvelope` and must join the business transaction. |
| Kafka publisher | Existing `OutboxPublisherJob` performs Kafka I/O outside the claim transaction and uses claim-token/lease fencing. |
| Topic/key | `identity.user-events.v1`; key is `payload.userId`. |
| Profile consumer | `IdentityEventConsumer` validates `identity.user.created` v1, producer, payload, and key. Invalid events go to the configured DLT through the existing error handler. |
| Profile persistence | `ProvisioningService` provisions once in a transaction; `JpaProfileRepository` serializes by user and refuses an existing profile, preventing overwrites. |

## Safe feature flag

Identity has a disabled-by-default `IdentityProvisioningEventPublisher` port and outbox adapter.
It creates the existing envelope with `{userId}` and writes the outbox row with a stable event
ID and user key; it never performs synchronous Kafka I/O.

Enablement requires both `identity.provisioning.enabled=true` and
`platform.messaging.outbox.enabled=true`; the topic defaults to `identity.user-events.v1` and is
configurable through `identity.provisioning.topic`.
