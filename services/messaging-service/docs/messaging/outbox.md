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

## Messaging service Firestore dispatch

Firestore and PostgreSQL are separate stores and do not participate in one transaction. The retained HTTP
writer uses a Firestore transaction to write a message and `PENDING` dispatch record together. Browser clients
write an authenticated member message and room sequence through the Rules-validated Firebase transaction;
they cannot create dispatch/outbox documents, so a direct client message may initially have no dispatch record.
The recovery worker scans those messages, stops at sequence gaps, and creates the deterministic dispatch/outbox
handoff. The dispatch ID is derived from conversation ID and client message ID. Repeating the same ID and
immutable content is idempotent; changing content for that ID is a conflict.

The recovery worker claims pending records with a token and lease, then enqueues an IDs-only event in
the PostgreSQL outbox. It marks the Firestore dispatch `OUTBOXED` only after the PostgreSQL enqueue
returns successfully and records that handoff as `outboxedAt`. A failed enqueue leaves the dispatch
recoverable; an expired lease can be reclaimed with a new fencing token. `OUTBOXED` means durable
acceptance by PostgreSQL, not Kafka delivery. Only the PostgreSQL publisher records `PUBLISHED` and
`publishedAt` after broker acknowledgement. Kafka publication remains at-least-once and uses the state
machine above. Message text stays in Firestore and is never included in the event payload.

## Schema

- `db/migration/optional/outbox/V1__create_outbox_table.sql` establishes the outbox table schema (`platform_outbox_event`) including claim-token and lease-until fencing.
- Loaded automatically by Flyway only when `platform.messaging.outbox.enabled=true`.

See `OutboxPersistenceServiceTest` and `OutboxPublisherJobTest` for token fencing, lease recovery,
DEAD behavior, and raw-payload publication.
