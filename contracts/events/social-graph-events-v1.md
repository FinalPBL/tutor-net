# Social Graph Events v1

The producer is Social Graph Service. The default topic is `social-graph.events.v1`.
Records use the shared envelope with `eventVersion: 1`, UUID `eventId`, UTC ISO-8601 `occurredAt`,
`producer`, optional trace/correlation/causation identifiers, and the payload below.
Transactional Outbox publishes at least once and retains the event ID across retries.

| Event type | Payload | Kafka key |
|---|---|---|
| `social-graph.follow.created.v1` | `followerUserId`, `followedUserId`, `followedAt` (UTC ISO-8601) | `followerUserId:followedUserId` |
| `social-graph.follow.deleted.v1` | `followerUserId`, `followedUserId` | `followerUserId:followedUserId` |
| `social-graph.connection.created.v1` | `userAId`, `userBId` | `userAId:userBId` |
| `social-graph.connection.deleted.v1` | `userAId`, `userBId` | `userAId:userBId` |

User IDs are logical Identity UUIDs. Connection IDs use PostgreSQL UUID order, smaller ID first.
Feed consumes the two directional events for followed-author ranking. Optional Neo4j consumes all
four. Notification can subscribe when its delivery policy is defined.

A stable key routes a relationship's messages to the same partition. The relay can publish a
retried record after a later change, so publication order can differ from database commit order.
Consumers deduplicate `eventId`. V1 emits no `sourceVersion` and does not guarantee convergence
when different events for the same relationship arrive out of order.
