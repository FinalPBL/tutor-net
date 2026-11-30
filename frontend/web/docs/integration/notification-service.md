# Notification Service — FE integration

Status (2026-11-30): **BLOCKED by BE-027** (every Identity access token is rejected with 401).
FE API layer ready: `src/entities/notification/api/notificationApi.js`,
`model/notificationQueries.js` (list, unread count, mark read, mark all read; per-user cache bound to
the session), local edge routes `:8087`. The Notifications page and the header badge stay on the
existing sample data until BE-027 is fixed; the UI wiring is kept as
[patches/notification-ui-wiring.patch](patches/notification-ui-wiring.patch)
(`git apply` from the repository root; it also updates `tests/notifications.test.jsx`).

## Contract (NotificationController, verified from source and the database)

| Method | Endpoint | Answer |
|---|---|---|
| GET | `/api/v1/notifications?page&size` | array of `{ id, type, title, body, data, readAt, createdAt }`, newest first |
| GET | `/api/v1/notifications/unread-count` | `{ count }` |
| PATCH | `/api/v1/notifications/{id}/read` | 204 (no "mark unread") |
| POST | `/api/v1/notifications/read-all` | 204 |

Types: `OFFER_RECEIVED` (to the learner), `OFFER_ACCEPTED`, `OFFER_REJECTED` (to the tutor). Title
and body are written by the server in Vietnamese; `data` is the Marketplace event payload
(`opportunityId`, `offerId`, …), so the UI links to `/opportunity/{opportunityId}`.

## Local run evidence

`tutornet-notification-local-postgres` (`127.0.0.1:55439`), Kafka `localhost:59094`, `:8087`,
`-Xmx256m`. The consumer read `marketplace.events.v1` from the start and stored 24 notifications
(13 received, 5 accepted, 6 rejected). `GET /api/v1/notifications/unread-count` with a valid
Identity token (accepted by Marketplace in the same second) → `401`, `WWW-Authenticate: Bearer`.
