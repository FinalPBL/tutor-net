# Feed read model

Feed owns two rebuildable PostgreSQL projections. `feed_items` stores the source type and ID,
logical author ID, source and visibility states, timestamps, and a compact JSONB card snapshot.
`feed_following_projection` stores the viewer-to-author relationships used by the ranking query.
There are no foreign keys to Identity, Social Content, Marketplace, or Social Graph.

## Card payloads

`SOCIAL_POST` cards contain `contentPreview`, `imageObjectKey`, `likeCount`, `commentCount`,
`authorName`, and `authorAvatarUrl`. `TUTORING_OPPORTUNITY` cards contain `title`,
`descriptionPreview`, `subjectId`, `subjectName`, `gradeId`, `gradeName`, `teachingMode`,
`locationSummary`, `onlinePlatform`, `sessionsPerWeek`, and `feeSummary`, plus author display fields.
Feed stores IDs and display snapshots only; opening the source card remains the source service's job.

Profile changes update author display fields on current cards. When a new card arrives, the
projection copies the latest author display fields already present on another card by that author.
For an author with no card yet, the first card may have null display fields until a later
`profile.changed` event is consumed. The Profile contract supports additive summary fields and
requires the Profile producer to publish them for full enrichment.

Skill events update subject and grade names on current opportunity cards. Names are also copied
from other cards that use the same taxonomy IDs. Since the ERD has no separate taxonomy cache,
the first opportunity can have null labels when the matching Skill event was consumed before any
card referenced that ID; a later Skill event fills them in.

## Ranking and pagination

The read query joins the local following projection by `follower_user_id = viewer` and
`followed_user_id = author`. It sorts the followed bucket first, then items by
`published_at DESC, id DESC`. The opaque cursor contains the viewer, optional item type, bucket,
timestamp, and Feed row ID. The API rejects a cursor created for another viewer or filter.

`limit` defaults to 20 and accepts 1 to 50. The query fetches one extra item to set `hasMore`; it
does not run a count query. New events and follow changes are eventually consistent and may change
the order between page requests.

## Rebuild and retention

Feed items can be rebuilt by replaying Social Content and Marketplace lifecycle events. Following
rank can be rebuilt by replaying Social Graph follow events. Inbox rows prevent duplicate event
application and are not part of the business read model. Source deletion is kept as a `REMOVED`
tombstone so an older replay does not make the item visible again. Hidden and removed rows are
filtered from the API.

For a full rebuild, stop Feed consumers, clear both Feed projection tables and the Inbox records
for consumer `feed-service-projection-v1`, reset the `${spring.application.name}-projection`
consumer group's offsets to the beginning of the retained source topics, then restart Feed. The
source topics must retain the required event history; reset only the Feed projection and its Inbox
records, not producer-owned data.
