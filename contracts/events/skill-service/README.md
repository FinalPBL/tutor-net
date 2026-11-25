# Skill service events

The Skill service owns the canonical catalogue and tutor-capability events. It publishes
to `skill.events` with `eventVersion: 1` and `producer: skill-service`.

Every record uses the shared envelope:

```json
{
  "eventId": "UUID",
  "eventType": "skill.skill.updated",
  "eventVersion": 1,
  "occurredAt": "2026-11-11T08:00:00Z",
  "producer": "skill-service",
  "traceId": "string or null",
  "correlationId": "string or null",
  "causationId": "UUID or null",
  "payload": {}
}
```

The Kafka key is the aggregate identifier already used by the application call site:
skill, subject, grade, relationship, or tutor user id. This preserves ordering for one
aggregate while allowing unrelated aggregates to scale independently.

| Event | Key | Payload |
|---|---|---|
| `skill.skill.created` | `skillId` | `skillId` |
| `skill.skill.updated` | `skillId` | `skillId` |
| `skill.subject.created` | `subjectId` | `subjectId` |
| `skill.subject.updated` | `subjectId` | `subjectId` |
| `skill.grade.created` | `gradeId` | `gradeId` |
| `skill.grade.updated` | `gradeId` | `gradeId` |
| `skill.relationship.created` | `relationshipId` | `relationshipId`, `sourceSkillId`, `targetSkillId`, `relationshipType` |
| `skill.tutor.capability.updated` | `tutorUserId` | `tutorUserId` |
| `skill.tutor.skills.updated` | `tutorUserId` | `tutorUserId` |

The event is inserted into `platform_outbox_event` in the same transaction as the business
mutation. Failed validation and rolled-back transactions produce no committed event.
Kafka is disabled by default (`KAFKA_ENABLED=false`), while the outbox is enabled by
default (`OUTBOX_ENABLED=true`). Pending records are retried with the existing lease,
claim-token, backoff, and `DEAD` state machine. A consumer must deduplicate by `eventId`,
ignore unknown payload fields, and tolerate replay.

Version 1 is additive-compatible: add optional fields only. A breaking payload change
requires a new event version and schema; never silently change an existing event type,
topic, key, or required field. Consumers own their projections and must not assume that
an event implies a synchronous downstream API call.

The Skill service is the producer owner. Consumers own their consumer groups, retry and
deduplication policy. No downstream consumer is claimed by this contract.

Each event schema is versioned as `<event-name>.v1.json` in this directory.
