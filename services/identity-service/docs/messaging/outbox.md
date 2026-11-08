# Transactional Outbox

## Status

`OutboxService`, `OutboxPersistenceService`, and `OutboxPublisherJob` provide an optional
platform outbox when `platform.messaging.outbox.enabled=true`. Use it when an event must be
persisted in the same local database transaction as the business mutation before Kafka delivery.

## State machine and claims

```text
PENDING -> PROCESSING -> PUBLISHED
                  \-> FAILED -> retry -> PROCESSING
                  \-> DEAD (terminal poison record)
```

A claim sets a random `claim_token` and `lease_until`. `markPublished` and `markFailed` update a
row only when its current token matches the worker's token. A worker whose lease expired and whose
record was reclaimed cannot overwrite the later claim. Lease recovery returns retryable records to
`PENDING` and turns exhausted records into terminal `DEAD`. Recovery also selects rows
with `FOR UPDATE SKIP LOCKED` and holds the locks until its transaction completes, so
it cannot overwrite a publisher update or a newer claim from another replica.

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

## Inbox transaction boundary

`InboxService.executeOnce` claims `(consumer, event_id)` using PostgreSQL
`INSERT ... ON CONFLICT DO NOTHING`. Only the transaction that inserts the row runs
`action`; a duplicate does not rely on a prior existence check or JPA merge. The insert
and action share a transaction, so a failed action rolls back the claim and permits retry.
The action must keep its database changes in that transaction; external side effects
are not made atomic by Inbox. Unrelated storage errors propagate instead of being
misclassified as duplicate delivery.

`PlatformPersistenceIT` covers concurrent delivery, rollback/retry, recovery while a
publisher holds a lock, and rejection of a stale claim against PostgreSQL.

## Schema

- `db/migration/optional/outbox/V200__create_outbox_table.sql` establishes the outbox table schema (`platform_outbox_event`) including claim-token and lease-until fencing.
- Loaded automatically by Flyway only when `platform.messaging.outbox.enabled=true`.

See `OutboxPersistenceServiceTest` and `OutboxPublisherJobTest` for token fencing, lease recovery,
DEAD behavior, and raw-payload publication.
