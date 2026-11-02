# Marketplace events (`marketplace-service`)

Topic `marketplace.events.v1` (override: `marketplace.events-topic`). Key = `opportunityId`, so all events of one
tutoring request arrive in order on one partition.

Same `EventEnvelope` as profile-service; `eventVersion` = 1, `producer` = `marketplace-service`.

```json
{
  "eventId": "UUID",
  "eventType": "marketplace.offer.accepted",
  "eventVersion": 1,
  "occurredAt": "2026-11-02T08:00:00Z",
  "producer": "marketplace-service",
  "traceId": "string or null",
  "correlationId": "string or null",
  "causationId": null,
  "payload": {
    "opportunityId": "UUID",
    "offerId": "UUID",
    "learnerUserId": "UUID",
    "tutorUserId": "UUID",
    "relationshipId": "UUID"
  }
}
```

| eventType | When | Payload | Who to notify |
|---|---|---|---|
| `marketplace.offer.created` | Tutor applies to a request | `opportunityId`, `offerId`, `learnerUserId`, `tutorUserId` | learner |
| `marketplace.offer.accepted` | Learner accepts an offer | the four above + `relationshipId` | tutor |
| `marketplace.offer.rejected` | An offer ends without being accepted | the four above + `reason` | tutor |
| `marketplace.opportunity.cancelled` | Learner cancels a request | `opportunityId`, `learnerUserId` | nobody directly; tutors get `offer.rejected` |

`reason` for `offer.rejected`:

- `REJECTED_BY_LEARNER`: the learner rejected this offer.
- `OTHER_OFFER_ACCEPTED`: the learner accepted a different offer on the same request.
- `REQUEST_CANCELLED`: the learner cancelled the request.

## Delivery

Written to the outbox in the same transaction as the change, so a rolled-back request publishes nothing.
At-least-once: a consumer may see the same `eventId` twice and must deduplicate on it (the template Inbox does
this). Unknown fields must be ignored so new payload fields are not breaking.

The outbox is on by default (`OUTBOX_ENABLED=true`). Kafka sending is off by default (`KAFKA_ENABLED=false`):
events then wait in `platform_outbox_event` as `PENDING` and go out once Kafka is enabled.
