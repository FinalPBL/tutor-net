# Profile Service events

> **Status: implemented on the Become a Tutor integration branch.** Profile publishes the
> decision and Identity consumes it when tutor verification, Kafka and the Inbox are enabled.

## `profile.tutor.verification.decided` v1

| | |
|---|---|
| Topic | `profile.events.v1` (same topic as `profile.changed`) |
| Kafka key | `payload.userId` (keeps one tutor's decisions in order) |
| Producer | `profile-service`, through its transactional outbox |
| Consumer | `identity-service`, group `identity-tutor-verification-v1` |
| Schema | [profile.tutor.verification.decided.v1.json](profile.tutor.verification.decided.v1.json) |

Published when an ADMIN decides a tutor verification
(`POST /api/v1/admin/tutors/{userId}/verification`): once per decision, not on submission.

```json
{
  "eventId": "6f0câ€¦", "eventType": "profile.tutor.verification.decided", "eventVersion": 1,
  "occurredAt": "2026-12-03T08:00:00Z", "producer": "profile-service",
  "payload": {
    "userId": "b1d2â€¦", "status": "VERIFIED",
    "decidedBy": "a9e1â€¦", "decidedAt": "2026-12-03T08:00:00Z"
  }
}
```

### What Identity does

| `status` | Identity | Sessions |
|---|---|---|
| `VERIFIED` | Grants `TUTOR` (keeps `LEARNER`) | Kept; the next token refresh carries `TUTOR` |
| `REJECTED` | Revokes `TUTOR` if present | All revoked, so no token keeps `TUTOR` |

Repeated decisions are no-ops. Each `eventId` is applied once (Identity inbox). Malformed events,
an unknown `status` or a key different from `userId` go to `profile.events.v1.DLT` after retries.
Identity audits the change as `ROLE_GRANTED:TUTOR` / `ROLE_REVOKED:TUTOR` with `decidedBy` as actor.
