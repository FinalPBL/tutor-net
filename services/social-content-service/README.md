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
| `POST` | `/images/upload-url` | Create a presigned MinIO PUT URL |

Content requests use JSON, for example `{"content":"...","imageObjectKey":"social-content/..."}`.
The API permits one optional image object key per Post. Upload URLs accept configured content types
and size limits (defaults: JPEG, PNG, WebP and 10 MiB) and return the content type that must be sent
with the PUT request. `MINIO_ALLOWED_CONTENT_TYPES` and `MINIO_MAX_UPLOAD_BYTES` configure these
limits. Object keys are scoped to the authenticated user's UUID, and a Post can only attach the
owner's key.

Public reads only return `ACTIVE` content. Learner/Tutor mutations require ownership; moderation
routes require `ROLE_ADMIN`. Hidden Posts cannot be commented on or liked. Likes toggle off on the
second request and the composite primary key prevents duplicate likes.

## Local configuration

Copy `.env.example` and provide PostgreSQL, Kafka, Identity and MinIO configuration for the
capabilities you intend to run. Security defaults to `DENY_ALL`; set `SECURITY_MODE=JWT` with
`JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, and `JWT_AUDIENCE` matching Identity. Local profile uses
`PERMIT_ALL` for development only. Outbox and Kafka are enabled by default; their local broker
address is `KAFKA_BOOTSTRAP_SERVERS`.

Set `MINIO_ENABLED=true`, `MINIO_ENDPOINT`, `MINIO_BUCKET`, `MINIO_ACCESS_KEY`, and
`MINIO_SECRET_KEY` to enable image URL issuance. Presigned URL lifetime is `MINIO_PRESIGN_DURATION`
(default `10m`). The configured bucket must already exist, and `MINIO_ENDPOINT` must be reachable
by both this service and the uploading client. The service checks bucket availability before signing
each URL. Binary images are never stored in PostgreSQL.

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

Docker is required for the PostgreSQL/Testcontainers migration integration tests. If Docker is not
available, those tests are reported as skipped by Testcontainers and must not be described as run.
