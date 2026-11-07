# Transactional Outbox

## Status

`OutboxService`, `OutboxPersistenceService`, and `OutboxPublisherJob` provide an optional
platform outbox when `platform.messaging.outbox.enabled=true` (disabled by default). When enabled,
the optional migration, Spring beans, and JPA entity are loaded for the capability. Use it when an
event must be persisted in the same local database transaction as the business mutation before
Kafka delivery.

## State machine and claims

```text
PENDING -> PROCESSING -> PUBLISHED
                  \-> FAILED -> retry -> PROCESSING
                  \-> DEAD (terminal poison record)
```

A claim sets a random `claim_token` and `lease_until`. `markPublished` and `markFailed` update a
row only when its current token matches the worker's token. A worker whose lease expired and whose
record was reclaimed cannot overwrite the later claim. Lease recovery returns retryable records to
`PENDING` and turns exhausted records into terminal `DEAD`.

`FOR UPDATE SKIP LOCKED` helps distribute claims, but it does **not** make delivery exactly-once.
Kafka network I/O occurs outside the database claiming transaction. The publisher sends the exact
stored JSON payload through `KafkaEventPublisher.publishRaw`; it does not deserialize and
reserialize the envelope. A crash after broker acceptance and before the fenced `PUBLISHED`
transition can cause a duplicate: the guarantee is **at-least-once**.

## Use

```java
outboxService.enqueue(topic, key, eventEnvelope);
```

Keep the call in the same local transaction as the mutation. Consumers that need deduplication use
`InboxService.executeOnce(consumer, eventId, action)`. Do not add an ad-hoc database-then-Kafka
sequence, 2PC, or an exactly-once claim without an explicit service design.

## Schema

- `db/migration/optional/outbox/V200__create_outbox_table.sql` establishes the outbox table schema (`platform_outbox_event`) including claim-token and lease-until fencing.
- Loaded automatically by Flyway only when `platform.messaging.outbox.enabled=true`.

See `OutboxPersistenceServiceTest` and `OutboxPublisherJobTest` for token fencing, lease recovery,
DEAD behavior, and raw-payload publication.
