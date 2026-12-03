# Scheduling events v1

Scheduling publishes at-least-once events through its service-owned transactional outbox when
`platform.messaging.outbox.enabled=true`. Consumers must deduplicate by `eventId`, tolerate replay,
and treat the event payload as an immutable snapshot. All timestamps are UTC ISO-8601 values and
`timeZone` is the originating IANA identifier.

| Event type | Topic | Key | Meaning |
|---|---|---|---|
| `scheduling.availability.published.v1` | `scheduling.events.v1` | `availabilityId` | Tutor made a bookable interval available. |
| `scheduling.session.requested.v1` | `scheduling.events.v1` | `sessionId` | Learner requested a relationship-scoped session. |
| `scheduling.session.confirmed.v1` | `scheduling.events.v1` | `sessionId` | Tutor confirmed the requested session. |
| `scheduling.session.cancelled.v1` | `scheduling.events.v1` | `sessionId` | A participant cancelled; the service records actor, time and reason. |
| `scheduling.session.completed.v1` | `scheduling.events.v1` | `sessionId` | Both participants confirmed completion. |
| `scheduling.session.disputed.v1` | `scheduling.events.v1` | `sessionId` | Participants made conflicting completion claims. |

The service does not claim exactly-once Kafka delivery. No payment, penalty, or subscription state
is part of these contracts.
