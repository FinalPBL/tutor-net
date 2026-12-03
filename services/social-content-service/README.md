# Social Content Service

Owns social Posts, Comments, Likes, moderation state and image object keys. Feed projection is a
separate consumer of the Post events in [`contracts/events/social-content-events-v1.md`](../../contracts/events/social-content-events-v1.md).
This service does not own Feed, Tutor Job Cards, Marketplace, messaging, or notifications.

## API

All routes are under `/api/v1`:

| Method | Route | Purpose |
|---|---|---|
| `GET` | `/posts?page=0&size=20` | Newest active posts (public) |
| `GET` | `/posts/{postId}` | Active post detail (public) |
| `POST` | `/posts` | Create a post as Learner/Tutor |
| `PUT` / `DELETE` | `/posts/{postId}` | Owner edits or physically deletes a post |
| `GET` / `POST` | `/posts/{postId}/comments` | List or create comments |
| `PUT` / `DELETE` | `/comments/{commentId}` | Owner edits or deletes a comment |
| `POST` | `/posts/{postId}/like` | Toggle the caller's Like |
| `POST` | `/posts/{postId}/moderation/{hide\|restore}` | Admin moderation |
| `POST` | `/comments/{commentId}/moderation/{hide\|restore}` | Admin moderation |
| `POST` | `/images/upload-url` | Create a presigned S3 PUT URL |

Content requests use JSON, for example `{"content":"...","imageObjectKey":"social-content/..."}`.
The API permits one optional image object key per Post. Upload URLs accept configured content types
and size limits (defaults: JPEG, PNG, WebP and 10 MiB) and return the content type that must be sent
with the PUT request. `S3_ALLOWED_CONTENT_TYPES` and `S3_MAX_UPLOAD_BYTES` configure these
limits. Object keys are scoped to the authenticated user's UUID, and a Post can only attach the
owner's key.

Public reads only return `ACTIVE` content. Learner/Tutor mutations require ownership; moderation
routes require `ROLE_ADMIN`. Hidden Posts cannot be commented on or liked. Likes toggle off on the
second request and the composite primary key prevents duplicate likes.

## Local configuration

Copy `.env.example` and provide PostgreSQL, Kafka, Identity and private S3 configuration for the
capabilities you intend to run. Security defaults to `DENY_ALL`; set `SECURITY_MODE=JWT` with
`JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, and `JWT_AUDIENCE` matching Identity. Local profile uses
`PERMIT_ALL` for development only. Outbox and Kafka are enabled by default; their local broker
address is `KAFKA_BOOTSTRAP_SERVERS`.

Set `S3_ENABLED=true` and `S3_BUCKET` to enable image URL issuance. AWS deployments use the
default AWS credential provider chain and keep `S3_ENDPOINT` empty; local S3-compatible tests may
set `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, and `S3_PATH_STYLE_ACCESS=true`. Presigned
URL lifetime is `S3_PRESIGN_DURATION` (default `10m`). The configured private bucket must already
exist when `S3_CREATE_BUCKET=false`, and `S3_ENDPOINT` must be reachable by both this service and
the uploading client when set. The service checks bucket availability before signing each URL.
Binary images are never stored in PostgreSQL.

## Database and events

Flyway owns `posts`, `comments`, and `post_likes` in V2. User UUIDs are logical Identity references
without cross-service foreign keys. Comments and Likes reference Posts with cascading deletes. The
Outbox is the platform optional capability enabled by service configuration; Post mutations enqueue
their event in the same database transaction. Delivery is at-least-once, so Feed must deduplicate.
Comment and Like mutations do not emit Feed events in v1.

## Verify and run

```cmd
.\mvnw.cmd -U -B -ntp clean verify
```

Docker is required. Migration and acceptance tests fail when Docker is unavailable;
they must never silently skip. After Maven verification, run:

```powershell
python scripts/test_verify_test_reports.py
python scripts/verify-test-reports.py
```

The report gate rejects missing/empty suites and any failures, errors or skips in
Surefire and Failsafe. It requires both DatabaseMigrationIT and SocialContentAcceptanceIT.
Root CI runs this gate for this service, builds/scans its image, and runs on PRs and
pushes to `feat/social-content-service`, `dev` and `main`. Feature-branch pushes do
not publish images. A local pass is not a GitHub CI result.

## Completed API additions

| Method | Route | Behavior |
|---|---|---|
| PUT | `/api/v1/posts/{postId}/like` | Set liked; safe to repeat |
| DELETE | `/api/v1/posts/{postId}/like` | Set unliked; safe to repeat |
| GET | `/api/v1/moderation/posts` | Admin-only paginated active and hidden posts |
| GET | `/api/v1/moderation/posts/{postId}/comments` | Admin-only paginated active and hidden comments |
| GET | `/api/v1/posts/{postId}/image-url` | Presigned GET URL for an active post's image |

Use PUT/DELETE for retries. The existing POST toggle remains for compatibility and
must not be retried automatically because a second toggle reverses the state.
Pagination uses zero-based `page`, `size=1..100`, and returns `items`, `page`, `size`,
`totalElements`. Missing/hidden public resources return 404; invalid data returns
400; authentication/authorization failures return 401/403; editing hidden content
returns 409. Infrastructure unavailability returns 503 where classified by adapters.
Errors use the existing Problem Detail contract.

Moderation state changes write actor, target, action and timestamp to the owned
`moderation_audit` table in the same transaction. Repeating an unchanged state does
not add a new state-change audit/event. Audit references are logical so deleting
content preserves the record. Post/comment mutations lock parent before child;
this serializes edits with hide/delete without requiring an API version contract.

Attaching an image verifies its existence, reported content type and actual stored
size. This checks storage metadata, not image decoding or malware scanning. The
object key must belong to the authenticated author. Read URLs expire after the
configured presign duration; an issued URL may remain usable until expiry after
moderation. New read URLs are refused for hidden/deleted posts.

Image objects are retained when a post is deleted or its image is replaced. No
automated destructive cleanup is enabled; any retention/deletion policy requires
an explicit product decision. Private bucket policy and object-store CORS must be
configured for the deployed Web/Mobile origins. This service does not create a
public bucket or store image bytes in PostgreSQL.

## Requirement evidence

`SocialContentAcceptanceIT` exercises real HTTP with RSA-signed Identity-shaped JWTs,
PostgreSQL 18, Kafka 4.1 and MinIO. It covers FR-13 lifecycle/moderation, AC-11
rejections without writes, AC-14 transactional failure/claim retry, image upload/read,
and AC-15's initial 50-user concurrent workload with data consistency assertions.
It does not implement Feed's consumer/deduplication or claim exactly-once delivery.
Feed must follow `contracts/events/social-content-events-v1.md` and deduplicate by eventId.

## Comment interactions

Authenticated Tutors and Learners can set or remove one like per comment using
PUT or DELETE /api/v1/comments/{commentId}/like. The comment list reports
likeCount and likedByActor for the current viewer. Only the author can delete
their comment through DELETE /api/v1/comments/{commentId}; deletion removes its
likes and updates the post's comment count through the existing engagement event.
