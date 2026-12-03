# ADR 0002: Messaging stores chat messages in Firestore

Status: proposed by the Messaging owner on 2026-11-03; needs team (and lecturer) agreement before merge.

The SRS planned messages, read state and devices in Messaging's own PostgreSQL, pushed over STOMP WebSocket. That
means building and testing the WebSocket layer, reconnect catch-up, offline delivery and the message tables
ourselves. Firestore gives realtime listeners, offline cache and reconnect out of the box.

## Decisions

- Messaging keeps a small PostgreSQL schema: `conversations` (one row per pair, `a < b`). It decides who may chat
  by calling Marketplace `GET /internal/v1/chat-eligibility` with the caller's JWT, and refuses on any failure
  (fail-closed).
- When a conversation opens, Messaging writes `conversations/{id}` with `members` to Firestore (Admin SDK). It
  signs clients into Firebase with a custom token (`POST /api/v1/chat-token`, uid = Identity user id).
- Clients read and write `messages` and `reads` directly in Firestore. Access is enforced only by
  [`firestore.rules`](../../services/messaging-service/firebase/firestore.rules): members only, sender = caller,
  server timestamps, no edits or deletes, one write per client message id. The rules have their own emulator tests.
- Only Messaging and its clients use the Firebase project. Database-per-service still holds; what changes is the
  team's PostgreSQL-only convention for this one service.

## Not in this version

- End-to-end encryption (FR-MS-01, FR-MS-08, BR-MS-02): messages are plaintext in Firestore, readable by Google
  and the project's admins. Devices and key envelopes are not built. Adding E2EE later means the client stores
  ciphertext in `text`; the rules do not change.
- `message.sent` to Notification (FR-MS-09): messages no longer pass through the service. Needs a Cloud Function
  or FCM later.
- Unread counts are computed by the client from `reads/{uid}.lastReadAt`.

## Consequences

Much less server code, and realtime/offline behaviour that we do not have to test ourselves. In exchange: a
Firebase project and service-account secret to manage, a vendor dependency and cost model, security that lives
in rules rather than Java, and message data outside our infrastructure (no shared backups, Flyway or local
PostgreSQL). Existing conversations stay open after a match ends; revoking access would mean removing the member
from the Firestore room.
