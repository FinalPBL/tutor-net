# Social Content Service

Owns General Social Posts, flat Comments, Likes, moderation status, and post media upload authorization. Tutoring Opportunities belong to Marketplace; News Feed belongs to Feed Service.

Implementation handoff (Vietnamese): [completed work, verification evidence, remaining work and DevOps review](docs/implementation-status.md).

## Local run

Start PostgreSQL, Kafka, and MinIO with `docker compose up -d`, then run `mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local`. Local HTTP uses port `8085`; the container server port remains `8080`. The compose stack publishes PostgreSQL on `55437`, Kafka on `59096`, and MinIO on `59000`/`59001`.

Copy `.env.example` to `.env` for Compose and export the same values in the shell used to launch the app if you change local credentials. The Compose stack creates the configured MinIO bucket. Production bucket provisioning and credentials are infrastructure-owned.

## API v1

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/posts` | Create a post |
| `GET` | `/api/v1/posts?limit=&offset=` | List active posts, newest first |
| `GET` | `/api/v1/posts/{postId}` | Read an active post |
| `PATCH` / `DELETE` | `/api/v1/posts/{postId}` | Owner update/delete; Admin may delete |
| `POST` / `GET` | `/api/v1/posts/{postId}/comments` | Create/list flat comments |
| `DELETE` | `/api/v1/comments/{commentId}` | Owner delete; Admin may delete |
| `POST` | `/api/v1/posts/{postId}/likes` | Toggle the caller's Like |
| `POST` | `/api/v1/media/uploads` | Issue a MinIO presigned PUT URL |
| `PATCH` | `/api/v1/admin/posts/{postId}/moderation` | Admin hide/restore a post |
| `PATCH` | `/api/v1/admin/comments/{commentId}/moderation` | Admin hide/restore a comment |

JWT mode requires `JWT_ISSUER_URI`, optionally `JWT_JWK_SET_URI`, and `JWT_AUDIENCE`. Identity tokens must expose `sub` as the user UUID and a `roles` array containing `LEARNER`, `TUTOR`, or `ADMIN`. `DENY_ALL` remains the default outside local/test profiles. Public GET routes expose active content only.

## Events and storage

`PostCreated`, `PostUpdated`, `PostHidden`, and `PostDeleted` use the shared event envelope and are written to the transactional outbox with the Post mutation. Contract: [`../../contracts/events/social-content-events-v1.md`](../../contracts/events/social-content-events-v1.md). Delivery is at least once; Feed consumers must deduplicate by event ID.

Media is uploaded directly by the client to MinIO with a short-lived signed URL. The resulting object key is accepted only under the requesting user's `posts/{userId}/` prefix. PostgreSQL stores the object key, never file bytes.

## Verification

Run `mvnw.cmd -U -B -ntp clean verify`. PostgreSQL migration integration tests use Testcontainers and are skipped when Docker is unavailable.

## CI and image publication

The repository workflow [Social Content Service CI](../../.github/workflows/social-content-service-ci.yml)
runs on this feature branch and on relevant changes in `dev`, `main`, and pull requests.
It requires secret scanning, CodeQL analysis, Maven verification, real PostgreSQL/Kafka
integration tests, and image/SBOM scans with no high or critical findings.
Integration reports with skipped tests fail the workflow.

Successful branch pushes publish `ghcr.io/finalpbl/tutor-net/social-content-service:<commit-sha>`.
The image runs as UID/GID `65532`, uses Java 21, and exposes port `8080`.
Verification reports, the SBOM, and security scan results are retained as Actions artifacts.
`SocialContentRuntimeIT` boots the complete application, verifies default request denial,
checks real Kafka delivery, and verifies that an outbox failure rolls back the post.
