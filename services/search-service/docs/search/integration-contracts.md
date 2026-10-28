# Projection contracts — DRAFT, simulated owners

The user authorized draft contracts for Search testing. These are NOT published
Profile/Skill/Scheduling/Review/Marketplace implementations. No Identity files change.

## Versioned event mode

Use the inherited EventEnvelope: eventId UUID, eventType, eventVersion=1, occurredAt,
producer, optional traceId/correlationId/causationId, payload.
Payload: `{ "id": "UUID", "revision": 1, "snapshot": { ... } }`.
Kafka key must equal payload.id. Revisions are positive, monotonic per owner/entity;
the same revision always denotes the same full fragment, including removals.

| Source | Producer | Topic | Event type | Snapshot |
|---|---|---|---|---|
| PROFILE | profile-service | search.profile.v1 | search.profile.snapshot | visible, fullName, bio, areaIds, modes, rates |
| SKILLS | skill-service | search.skills.v1 | search.skills.snapshot | capabilities: subjectId, gradeIds, skillIds |
| AVAILABILITY | scheduling-service | search.availability.v1 | search.availability.snapshot | windows: start, end (UTC instants) |
| REPUTATION | review-service | search.reputation.v1 | search.reputation.snapshot | averageRating (nullable), reviewCount |
| OPPORTUNITY | marketplace-service | search.opportunity.v1 | search.opportunity.snapshot | status, title, subjectId, gradeId, areaIds, modes, budget, preferredWindows, createdAt, expiresAt |

Rate/budget: amount decimal (nonnegative, up to two fractional digits), currency
ISO 4217, billingUnit HOUR/SESSION/MONTH. Query mode ONLINE or OFFLINE; source expands
BOTH into both. Identifiers are UUIDs. No private contact/file information is accepted.
Visibility false and non-OPEN status act as tombstones; later events from other owners
cannot restore visibility. Producers must emit revisions for every change and deletion,
including identity/visibility changes and taxonomy updates affecting Tutor membership.
Unknown envelope versions/types/producers or invalid snapshots must not update ES.

These dedicated draft topics intentionally differ from Profile's existing
`profile.events.v1` invalidation events. Never route the latter into the draft decoder.

## Export contract for rebuild

Each source has its own configured base URL and optional service bearer credential.
Search calls `GET {baseUrl}/internal/v1/search-export?source=PROFILE[&snapshotId=...&cursor=...]`.
The first request opens a stable snapshot. Response:

```json
{
  "snapshotId": "opaque-stable-token",
  "items": [{"id": "UUID", "revision": 1, "snapshot": {}}],
  "nextCursor": null
}
```

`items` contains at most 500 fragments, the source matches the requested owner,
subsequent pages preserve snapshotId, cursors advance and null marks complete.
Snapshots must enumerate all entities existing at their start; events cover all later
changes, including deletes. An empty complete snapshot is valid. Revisions use the same
ordering as live events. Snapshot expiry/error fails the job; no silent partial export.
For Tutor all four sources are mandatory; Opportunity requires Marketplace.
Full restore depends on these guarantees and durable source event delivery, not just counts.

## Existing Profile notification compatibility

The real local Profile proposal emits profile.changed/profile.rate.changed, version 1,
payload.userId and a Kafka key equal to userId on profile.events.v1. A separate opt-in
adapter reads GET /internal/v1/profiles/{userId} with a configured service JWT and
profile.projection.read scope. No OAuth issuer is invented. Credential issuance,
renewal, export/source revision and account invalidation delivery remain GAP-01/02/07.
For this mode, serialize snapshot fetch and Profile replacement with the same Search
index lock; do not mix versioned PROFILE events or run Tutor rebuild from draft exports.

## Local evidence

Postman simulation in this service provides the owner export endpoints and the existing
Profile snapshot shape. Its data are fixtures, not real profiles. The actual Search app,
PostgreSQL, Elasticsearch and Kafka are exercised separately. No remote mock is pushed
or deployed. Owner mock discovery is not used to imply a published contract: these
endpoints are explicitly a user-authorized local draft.
