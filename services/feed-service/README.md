# Feed Service

Feed Service serves a paginated Home/News Feed containing Social Posts and open Tutoring
Opportunities. It owns a rebuildable PostgreSQL read model and consumes source events
asynchronously, so `GET /api/v1/feed` never calls Social Content, Marketplace, Social Graph,
Profile, or Skill services.

## Feed API

`GET /api/v1/feed?limit=20&itemType=SOCIAL_POST&cursor=...` returns `{ items, nextCursor, hasMore }`.
`itemType` is optional and accepts `SOCIAL_POST` or `TUTORING_OPPORTUNITY`; `limit` defaults to 20
and is capped at 50. The cursor is opaque and bound to the authenticated user and item type.

JWT users with `ROLE_LEARNER` or `ROLE_TUTOR` may read the feed. The authenticated subject must be
the Identity user UUID. Each item contains its Feed row `itemId`, source `itemType` and `sourceId`,
`authorUserId`, `followedAuthor`, `publishedAt`, and a type-specific `payload`. `sourceId` is the id
used by Social Content or Marketplace actions.

Ranking v1 puts visible cards from followed authors first. Each group sorts by `publishedAt DESC`
and then Feed item UUID descending for stable keyset pagination. No ranking weights or content
relevance score are invented. Hidden and removed source items are excluded. The SQL schema and
projection fields are documented in [the Feed read model](docs/feed/read-model.md).

## Event input

Feed uses an Inbox record and database projection update in one local transaction. The Inbox makes
redelivery idempotent; Kafka delivery remains at least once. A failed projection rolls back its
Inbox record so Kafka retry can process it again. Unknown event types are ignored for additive
compatibility. Source events and expected payloads are listed in
[integration contracts](docs/feed/integration-events.md).

Source lifecycle mapping:

- Social Post `ACTIVE` -> `VISIBLE`, `HIDDEN` -> `HIDDEN`, `DELETED` -> `REMOVED`.
- Tutoring Opportunity `OPEN` -> `VISIBLE`, `CLOSED` or `CANCELLED` -> `HIDDEN`.
- Follow creates a local relationship row; unfollow deletes it.

## Local setup

Set PostgreSQL and Kafka endpoints in `.env`; copy `.env.example` for the expected variables. Kafka
and Inbox are enabled by default because this service is an event projection. `KAFKA_ENABLED=true`
requires `INBOX_ENABLED=true`. Event topics can be overridden with `FEED_*_TOPIC` variables.

```cmd
docker compose up -d
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
```

Migrations create only `feed_items` and `feed_following_projection` as business read-model tables;
the optional platform Inbox migration is selected because consumption requires deduplication. User
UUIDs are logical references. There are no cross-service foreign keys and Feed does not own source
records.

## Build and verification

The generated service retains the repository's standard verification gate:

```cmd
.\mvnw.cmd -U -B -ntp clean verify
```

Docker is required for PostgreSQL/Kafka Testcontainers integration tests.
