# Transaction Boundaries

## RULE
A transaction boundary belongs at the application use-case level when it coordinates domain state and outbound persistence ports.

## WHY
Transactions define business consistency, not HTTP delivery or JPA implementation details. Putting transactions in controllers spreads business rules; putting them only in repositories makes multi-step invariants unsafe.

## BAD SHAPE
```
REST Controller (@Transactional)
  → JpaRepository.save()
  → KafkaTemplate.send()
```

Problems:
- Transport layer owns business consistency
- Kafka network operation runs inside DB transaction
- Crash after Kafka but before DB commit can create inconsistency

## CORRECT SHAPE
```
REST Controller
  → Application Use Case (@Transactional)
      → Domain rules
      → Outbound persistence port
      → Outbox port (same DB transaction)

OutboxPublisherJob (separate transaction per claim/transition)
  → claims pending rows
  → Kafka publish OUTSIDE DB transaction
  → marks state in separate transaction
```

## Outbox-Specific Transactions

`OutboxPersistenceService` uses these boundaries:

| Method | Transaction | Purpose |
|---|---|---|
| `claimBatch` | DB transaction | `FOR UPDATE SKIP LOCKED`, move rows to PROCESSING, increment attempts, assign claim token and lease |
| `markPublished` | DB transaction | Move row to PUBLISHED after Kafka success only when the caller's claim token still matches |
| `markFailed` | DB transaction | Fenced token-matched retry/backoff or terminal DEAD transition |
| `recoverAbandoned` | DB transaction | Reclaim expired PROCESSING leases and clear claim fence |
| `OutboxPublisherJob.publishBatch` | **No surrounding DB transaction** | Makes network calls to Kafka outside DB transaction |

## Outbox Delivery Guarantee

The guaranteed delivery model is **at-least-once publication**.

Unavoidable failure window:

```
Kafka publish succeeds
    ↓
Process crashes before markPublished()
    ↓
Row remains PROCESSING / is recovered
    ↓
Event may be republished
```

`FOR UPDATE SKIP LOCKED` prevents workers from simultaneously claiming the same row **during a claim transaction**. Claim-token/lease fencing prevents a stale worker from changing a later claim. Neither mechanism makes delivery exactly-once.

Consumers that need logical once-only processing must use `InboxService` or business idempotency.

## CQRS Clarification

For a future service that selectively applies logical/single-store CQRS, commands own the application-use-case transaction and enforce state transitions. Queries do not mutate; use a read-only transaction only when justified. The Outbox is used only when a command needs reliable integration-event publication, not to make CQRS work. See [`cqrs.md`](cqrs.md).

## HTTP Transactions

Controllers should not be transactional by default. They should:
1. Deserialize/validate transport DTO
2. Invoke inbound application port
3. Translate result to HTTP response

## Exceptions

Read-only query transactions can be justified in application query use cases. Document why if the read needs repeatability or lazy navigation.
