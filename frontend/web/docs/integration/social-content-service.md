# Social Content Service — FE integration

Status (2026-11-30): **INTEGRATED & VERIFIED (local, via local edge `:8086`)** — Home feed posts,
composer, likes, comments, image upload, delete own post. Browser smoke:
`e2e/selenium/smoke/social-smoke.mjs` (publish with image → feed → like → comment → reload →
delete) PASS.

## Endpoints used

| Method | Endpoint | FE |
|---|---|---|
| GET | `/api/v1/posts?page&size` | Home feed (`useSocialPosts`, infinite pages; `{ items, page, size, totalElements }`) |
| POST | `/api/v1/posts` `{ content, imageObjectKey? }` | Composer (`useCreateSocialPost`) |
| DELETE | `/api/v1/posts/{id}` | "Delete post" on own posts (403 for others) |
| PUT / DELETE | `/api/v1/posts/{id}/like` | Like / unlike (idempotent; card takes `{ liked, likeCount }`) |
| GET / POST | `/api/v1/posts/{id}/comments` | Comments panel (first page) |
| DELETE | `/api/v1/comments/{id}` | Delete own comment |
| POST | `/api/v1/images/upload-url` `{ contentType, contentLength }` | Presigned PUT URL (signed with `content-length`), file sent with `fetch` (no bearer token) |
| GET | `/api/v1/posts/{id}/image-url` | Signed read URL for the post image |

Not used: `PUT /posts/{id}`, `PUT /comments/{id}` (no edit UI yet), moderation endpoints (ADMIN,
denied by the edge).

## Contract vs existing UI (no contract change)

- Text is required (`@NotBlank`); one image (JPEG/PNG/WebP, ≤ 10 MB). The composer keeps its layout:
  one photo, text required, **PDF documents and visibility shown disabled** with the reason.
  The 1000-character limit is the existing FE rule (the server has none).
- Posts carry `authorUserId` only. The name comes from the public learner profile
  (`GET /api/v1/learners/{id}`, 404 unless the learner has a public completed profile); otherwise
  "TutorNET member"; own posts read "You". **BACKEND_CONTRACT_GAP:** no author name/avatar/role on
  posts and comments.
- Follow is not offered on real posts: Social Graph is not part of this build (only on
  `origin/feat/social-graph-service`, `origin/integration/four-social-services`).
- "Save" and "Share" stay local (no contract).

## Local run

`postgres:18-alpine` `tutornet-social-content-local-postgres` (`127.0.0.1:55438`, `social_content_db`),
S3 = the Profile local S3 container (`127.0.0.1:59100`, bucket `social-content`, created on start),
Kafka `localhost:59094`. Environment: `SPRING_PROFILES_ACTIVE=local SECURITY_MODE=JWT APP_PORT=8086`,
`JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, `JWT_AUDIENCE=tutornet-api` (this service reads `JWT_*`, not
`IDENTITY_*`), `S3_ENABLED=true S3_PATH_STYLE_ACCESS=true S3_CREATE_BUCKET=true`. Run with
`-Xmx320m` on an 8 GB machine.
