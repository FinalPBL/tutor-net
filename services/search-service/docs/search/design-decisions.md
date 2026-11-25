# Search implementation decisions — 27/10/2026

Scope: only `services/search-service/`. Identity, Profile, other services, root contracts,
Gateway and infrastructure are read-only. The user authorized the complete Search plan,
the filter semantics below, and local draft contracts with simulated producers.

## Query contract

- AND across filter groups; OR within repeated subject/grade/location values. A subject
  and grade must match the same capability, a price the same rate, and both endpoints
  of a requested interval the same availability window.
- Prices use inclusive bounds, explicit ISO currency and HOUR/SESSION/MONTH billing
  unit. No currency or billing-unit conversion. Location means teaching area.
- Availability is normalized into UTC concrete intervals by the source. Query interval
  must fit entirely inside one window. Recurrence/exception expansion belongs to Scheduling.
- Unrated tutors do not match `minRating`. Missing source data is not a fabricated zero.
- Bounded offset pagination: page starts at 0, size 1–100, window at most 10,000.
  It is a live view, not a frozen snapshot across pages. Stable ID tie-breaker.
- Sort defaults to ID ascending (technical enumeration, no ranking); optional explicit
  price ascending/descending and rating descending for Tutor, newest for Opportunity.
  No weighted relevance, keyword search, paid boost or ranking policy is invented.
- Query uses only Elasticsearch. JWT verification may use JWKS; no business owner calls.
- Private Tutor fields and closed Opportunity contents are removed from their fragments;
  revision tombstones remain to prevent resurrection by old messages.

## Activation and security

`search.enabled=false` and all platform optional capabilities remain off by default.
Enable Search explicitly with complete issuer/JWKS/audience configuration. A narrow
Search JWT filter chain protects Search routes while the inherited DENY_ALL fallback
remains. Learner/Tutor roles are accepted only from validated JWT claims. Operations
require `search.rebuild` scope and an allowlisted `client_id`, not a user role alone.
Signature validation does not provide immediate session revocation (Identity ADR 0002/3).
No token endpoint or credentials are created in Identity.

Kafka is explicitly selected for projection and enabled separately. Outbox, Inbox,
REST Idempotency and Cache remain off. Duplicate/reordered projection writes use
source revision comparisons in Elasticsearch; this is projection concurrency control,
not a replacement Inbox or an exactly-once delivery guarantee.

## Stores and rebuild

Use inherited RestClient and JSON mapper for the Elasticsearch REST protocol. A second
HTTP client library is unnecessary for the bounded operations used here. Test server
version: Elasticsearch 9.1.5; select a supported deployment version independently.
Mapping is strict, versioned and service-owned. PostgreSQL contains the 12 ERD columns
plus CHECK/unique/index constraints, no duplicate Tutor/Opportunity read model.

Rebuild uses versioned, paginated owner exports and live dual-writing. Register the
new target before opening snapshots. All projection writers and cutover share a short
PostgreSQL advisory transaction lock per index type. Snapshots cannot overwrite newer
live fragments. A separate session lock elects one rebuild worker per type; queued
jobs are durable. After worker death, an acquired abandoned job is reconciled from the
actual alias: completed cutover becomes SUCCEEDED, otherwise FAILED and a fresh job is
required. No automatic resume or invented offset/checkpoint columns.

The dual-write guarantee requires every writer to go through Search and the source
export/event contract in integration-contracts.md. Store effects and DB commits are not
atomic; replay is required after an interrupted write. Alias failure is reconciled
before marking the job failed. Old indices are retained; no automatic deletion/rollback.

Default service activation does not require source HTTP contracts just to query data.
Rebuild rejects an unconfigured source set; live integrations remain gaps, even when
the same flow succeeds against simulations. Legacy Profile notifications may be used
with a separately supplied service JWT; without source revision/export they cannot
prove full rebuild correctness and are kept distinct from the versioned draft mode.

## Technical references

- [Elasticsearch update API](https://www.elastic.co/docs/api/doc/elasticsearch/operation/operation-update): scripted updates compare each source's revision.
- [Aliases](https://www.elastic.co/docs/manage-data/data-store/aliases): validate all actions, use must_exist for removal and inspect the resulting alias; DB metadata is a separate commit.
- [Nested mappings](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/nested): preserve capability/rate/window element relationships.

These are Search-local implementation decisions for the authorized prototype. They do
not publish producer contracts or authorize changes to another service.

## Instantiated baseline and local adaptations

Source was the workspace template working tree at Git HEAD
`870c85c020bbd5cc2fe08b3860da2195aa330c3e`, including existing uncommitted template work.
It was instantiated only through `scripts/create-service.ps1` after dry-run and
preserving/checksumming the original PLAN. Baseline `clean verify`: 138 unit/architecture
and 11 integration tests, zero failures/errors/skips. The protected source snapshot
contained 168 template files; SHA256 of its sorted relative-path/hash JSON manifest:
`ed0d48c566e580b0608d1dad3899e22fb16f71d249c6008e9b9ffd650f168bca`.
This identifies the local input; it is not a claim that HEAD alone reproduces that tree.

Search-local adaptations to the inherited foundation:

- Order the existing Flyway capability customizer before the Search customizer, so
  Search migrations are appended after capability locations instead of discarded.
  Test confirms exact Search metadata and no disabled optional tables.
- Fix structured event logging collisions between MDC and SLF4J key/value context.
  Shared request context is reused; divergent client event IDs get `eventRequestId`
  (and equivalent names) while metadata is nested under `metadata`. This prevents
  duplicate JSON fields from dropping Search HTTP completion logs. A regression
  test verifies unique keys with MDC and conflicting metadata.

These changes exist only in the instantiated Search copy. Template, Identity,
Profile, contracts at root and infrastructure were checked read-only. JDBC was
chosen for the small operational table because transaction/session advisory locks
are explicit; a parallel JPA entity/repository would add no useful behavior.

## Limits of the first local delivery

No production deployment, Gateway routing or source producer is provisioned.
The mappings have one primary shard and no replicas for the verified local setup.
The service uses individual conditional updates, not Elasticsearch bulk; bulk-item
failure handling is therefore outside this implementation. No Kafka watermark or
source-lag SLA is invented. Full restore/cutover relies on durable event delivery,
monotonic revisions and complete stable source exports; simulations exercise those
assumptions but cannot certify real producers. Scheduling recurrence expansion,
taxonomy labels/rename resolution and authoritative Offer/Accept remain owner work.

Missing aliases are initialized per index type under the same writer lock, both at
startup and before enqueueing a rebuild. Initialization always creates a fresh
`*-v1-bootstrap-<uuid>` with the inherited IdGenerator. It never reconnects a
retained generation that may contain stale public data. A tested restore deletes
the serving index, keeps a historical index with an unrelated document, then
rebuilds exclusively from owner exports into a new generation.
