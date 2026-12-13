# Projection contracts — dedicated snapshots and legacy notifications

Dedicated snapshot envelopes are consumed by Search on the `search.*.v1` topics. Legacy
owner invalidation events remain separate compatibility paths and are never relabeled as
dedicated snapshots.

## Versioned event mode

Use the inherited EventEnvelope: eventId UUID, eventType, eventVersion=1, occurredAt,
producer, optional traceId/correlationId/causationId, payload.
Payload: `{ "id": "UUID", "revision": 1, "snapshot": { ... } }`.
Kafka key must equal payload.id. Revisions are positive, monotonic per owner/entity;
the same revision always denotes the same full fragment, including removals.

| Source | Producer | Topic | Event type | Snapshot |
|---|---|---|---|---|
| PROFILE | profile-service | search.profile.v1 | search.profile.snapshot | visible, fullName, bio, areaIds, modes, rates |
| SKILLS | skill-service | search.skills.v1 | search.skills.snapshot | capabilities: subjectId, gradeIds, skillIds; top-level skillIds |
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

The top-level SKILLS `skillIds` list is the owner's independent skill catalog membership;
it is not inferred from `teachingPairs` or capability-level `skillIds`. Search maps both
representations separately. Existing strict v1 tutor indices receive only an additive
`skills.skillIds` keyword mapping after schema validation. Strict v2 aliases are rejected
by this v1-only bootstrap path; a v1 mapping is never applied to a v2 generation.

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

## Branch audit — 2026-11-25

Classification: **EXTEND** existing notification/snapshot adapters and projection ports.
Fetched the three requested branches from origin; read owner code without checking it
out into this service or changing any owner. These revisions are source evidence,
not evidence that those services are deployed or reachable:

| Owner branch | Commit | Evidence read |
|---|---|---|
| `origin/feat/profile-service` | `bafdfdd47d4566c2ec994f61fcaeea887df582b5` | `InternalProfileController`, `InternalProjectionService`, `Responses`, `ProfileEventJournal` |
| `origin/feat/skill-service` | `8f6c280fe85e1f832179c4d2309467e4bd5d2dce` | `TutorCapabilityController`, `TutorCapabilityDto`, `TutorCapabilityService`, `SkillOutboxEventPublisher`, `SecurityConfiguration` |
| `origin/feat/marketplace-service` | `7b5c4c141f5ecd62dd9e8aaed19ebb66beb9985a` | `OpportunityController`, `OpportunityService`, `MarketplaceDto`, `MarketplaceEventJournal` |

Paths above are relative to each owner's `src/main/java/com/tutornet/<owner>/`.
Use `git show <commit>:services/<owner>-service/<path>` to reproduce the inspection.

### Profile: reuse the existing adapter

The branch still publishes notification-only `profile.changed` and
`profile.rate.changed` on `profile.events.v1`. Its internal snapshot has the nested
`tutor.tutor` shape already decoded by Search, with HOUR/SESSION/MONTH rates and
ONLINE/OFFLINE/BOTH modes. No second adapter is needed. The snapshot checks current
Identity access context and can return `tutorPublic=false`. That does **not** prove
that every Identity lock/role removal causes a Profile notification; GAP-07 remains.
Service JWT issuance/renewal and stable versioned export also remain open.

### Skill: opt-in notification compatibility implemented

Set `SEARCH_LEGACY_SKILL_ENABLED=true`, `SEARCH_SKILL_URL`, and an externally supplied
`SEARCH_SKILL_TOKEN`, together with `SEARCH_ENABLED=true` and `KAFKA_ENABLED=true`.
The flags default to false. The URL must be HTTPS except for loopback tests.
Search consumes `skill.tutor.capability.updated` and `skill.tutor.skills.updated`
from `skill.events`, producer `skill-service`, envelope version 1, key equal to
`payload.tutorUserId`. Other well-formed event types on this shared topic are ignored;
taxonomy-wide invalidation is not implemented by pretending those events identify a Tutor.

The adapter calls `GET /api/v1/tutors/{tutorUserId}/capability` with the supplied
Bearer credential. The branch requires a valid Identity access token; it does not
publish a dedicated Search service-client grant. Provisioning and renewal must be
settled with the owners before enabling live integration. Do not borrow an end-user
token or assume the draft export credential has the right access.

Response fields are `tutorUserId`, `teachingPairs: [{subjectId, gradeId}]`, independent
`skillIds`, and `updatedAt`. Search preserves each teaching pair. It does not attach
independent skill IDs to every subject/grade, nor manufacture a revision from
`updatedAt`. The current Search API does not filter by skillId; per-capability
`skillIds` are empty in this mode until a relationship contract is agreed.

Read and replacement share the existing Tutor writer lock, including HTTP fetch.
Duplicate/late invalidations re-read current owner state. Empty teachingPairs clears
old pairs; 401/404/5xx, timeout, malformed lists or mismatched Tutor ID leave the prior
projection unchanged and fail for retry/DLT handling. Skill writes cannot restore a
hidden Profile. Versioned SKILLS drafts are rejected when this mode is enabled;
Tutor rebuild is rejected with `SKILL_EXPORT_VERSION_REQUIRED` because no stable
export/source revision is published. No initial catalog scan is invented: existing
Tutors need owner notification replay or an agreed bootstrap/export contract.
Switching between draft and notification modes requires coordinated reinitialization
and replay; do not reuse revision-1 legacy fragments as a versioned source baseline.

## Branch follow-up — 2026-12-02

Re-read owner branches; owner code is still unchanged by Search:

| Owner branch | Commit | Evidence read |
|---|---|---|
| `origin/feat/skill-service` | `319b49b0` | `TutorCapabilityController` (same contract as above) |
| `origin/feat/marketplace-service` | `f9a66dbc` | `OpportunityController`, `MarketplaceEventJournal`, `OpportunityService`, `OfferService`, `OpportunityDetails` |
| `origin/feat/review-reputation-service` | `5a52dcd6` | `ReviewController`, `OutboxReviewEvents`, `Reputation`, `HttpReviewEligibility` |

### Review: dedicated event-carried reputation

Review now persists a monotonic per-tutor `search_revision` in its authoritative reputation
summary row and emits `search.reputation.snapshot` on `search.reputation.v1` in the same
transaction as the review write. The payload is `{id, revision, snapshot}` where `id` is the
tutor UUID and the snapshot contains only `averageRating` and `reviewCount`.

### Scheduling: dedicated event-carried availability

Scheduling persists a monotonic per-tutor revision in `scheduling_search_revisions` and emits
`search.availability.snapshot` on `search.availability.v1` in the same transaction as an
availability publish or cancellation. The snapshot contains active UTC `{start,end}` windows;
an empty window list is the authoritative no-availability state.

### Legacy Review: opt-in event-carried reputation

Set `SEARCH_LEGACY_REPUTATION_ENABLED=true` with `SEARCH_ENABLED=true` and
`KAFKA_ENABLED=true`. Search consumes `review.events.v1`, producer `review-service`,
envelope version 1, key equal to `payload.tutorUserId`. Only `reputation.updated` is
used; its payload `{tutorUserId, averageRating, reviewCount, updatedAt}` is the whole
summary, so no owner read or credential is needed. `reviewCount=0` is stored with a
null rating. `review.created` and `review.visibility-changed` are ignored because
Review publishes the recomputed summary itself.

There is no source revision: Search uses the envelope `occurredAt` (microseconds) as
the fragment revision and skips an event older than the stored one, so a replayed
older record (for example from the DLT) cannot overwrite a newer summary. Versioned REPUTATION drafts are
rejected and Tutor rebuild fails with `REPUTATION_EXPORT_VERSION_REQUIRED`.

Owner blocker (BACKEND_CONTRACT_GAP, not fixed here): Review creates a review only
after `GET {REVIEW_ELIGIBILITY_URL}?learningRelationshipId=` returns
`{learningRelationshipId, learnerUserId, tutorUserId, completedSessionCount}`. No
audited owner serves it (Marketplace exposes only `/internal/v1/chat-eligibility`;
no Scheduling service exists), so no `reputation.updated` is produced yet.

### Marketplace: opt-in event-carried opportunities implemented, gaps remain

Set `SEARCH_LEGACY_OPPORTUNITY_ENABLED=true` with `SEARCH_ENABLED=true` and
`KAFKA_ENABLED=true`. Search consumes `marketplace.events.v1`, producer
`marketplace-service`, envelope version 1, key equal to `payload.opportunityId`:

| Owner event | Search fragment |
|---|---|
| `marketplace.opportunity.created` / `.updated` | full snapshot mapped below |
| `marketplace.opportunity.cancelled` | `DELETED` |
| `marketplace.offer.accepted` | `CLOSED` (`OfferService` closes the opportunity but emits no opportunity event) |
| other `marketplace.offer.*` | ignored |

Mapping: status OPEN/CLOSED kept, CANCELLED becomes DELETED; teachingMode BOTH becomes
ONLINE+OFFLINE; title, subjectId, gradeId and createdAt are copied. Search does **not**
invent the fields the owner lacks:

- `areaIds` stay empty: the owner sends province/district text, not Location IDs.
- `budget` stays null: feeAmount/feeUnit have no currency.
- `preferredWindows` stay empty: the owner sends weekday/local-time preferences.

Such opportunities therefore match no area or price filter. Same ordering limitation
as Review: no revision, partition order only. Versioned OPPORTUNITY drafts are
rejected and rebuild fails with `OPPORTUNITY_EXPORT_VERSION_REQUIRED`.

Remaining owner work (proposal, not authorized here): Location area IDs, currency,
absolute or timezone-qualified windows, a monotonic revision, a stable export and a
read credential.

### Search access-token compatibility

The Skill/Marketplace branches accept Identity access tokens with JOSE `typ=at+jwt`.
Search now accepts that header in addition to its existing JWT/no-type test contract;
other types are rejected. Signature, timestamp, required expiration, issuer, audience
and endpoint role checks remain active. This is token-format compatibility, not proof
of a live Identity integration or a service credential issuance flow.
