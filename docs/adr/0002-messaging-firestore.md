# ADR 0002: Messaging stores chat messages in Firestore

Status: proposed by the Messaging owner on 2026-11-03; needs team (and lecturer) agreement before merge.
Revised 2026-12-04: clients write messages to Firestore, then ask Messaging to announce them (see Decisions).

The SRS planned messages, read state and devices in Messaging's own PostgreSQL, pushed over STOMP WebSocket. That
means building and testing the WebSocket layer, reconnect catch-up, offline delivery and the message tables
ourselves. Firestore gives realtime listeners, offline cache and reconnect out of the box.

## Decisions

- Messaging keeps a small PostgreSQL schema: `conversations` (one row per pair, `a < b`). It decides who may chat
  by calling Marketplace `GET /internal/v1/chat-eligibility` with the caller's JWT, and refuses on any failure
  (fail-closed).
- When a conversation opens, Messaging writes `conversations/{id}` with `members` to Firestore (Admin SDK). It
  signs clients into Firebase with a custom token (`POST /api/v1/chat-token`, uid = Identity user id).
- **Clients write messages, Messaging announces them.** A member writes
  `conversations/{id}/messages/{messageId}` (`senderId`, `text`, `sentAt`) directly to Firestore; the rules check
  member, sender = caller, text 1–4,000 characters, server time, create only. The client then calls
  `POST /api/v1/conversations/{id}/messages/{messageId}/notify`; Messaging checks the message exists and is the
  caller's, and records `messaging.message.sent` (ids only, never the text) in its outbox → Kafka → Notification.
- **Receiving is a Firestore listener.** Clients read `messages` live (`onSnapshot`, ordered by `sentAt`).
  Access is enforced by [`firestore.rules`](../../services/messaging-service/firebase/firestore.rules): members
  only, no client writes to conversations. The rules have their own emulator tests.
- **Read state is written by the client.** A member writes only their own `conversations/{id}/reads/{uid}` with
  the single field `lastReadAt = request.time` (server time; the rules reject anything else). Messages with
  `sentAt <= lastReadAt` are read. There is no REST endpoint for it: read state has no side effects and concerns
  only that member.
- Only Messaging and its clients use the Firebase project. Database-per-service still holds; what changes is the
  team's PostgreSQL-only convention for this one service.

Why the separate notify call: Firestore never calls our services, and a Cloud Function needs the paid plan. The
cost: if the notify call fails, the recipient is not notified (the client retries), and rules cannot rate-limit a
signed-in user.

## Not in this version

- End-to-end encryption (FR-MS-01, FR-MS-08, BR-MS-02): messages are plaintext in Firestore, readable by Google
  and the project's admins. Devices and key envelopes are not built. Adding E2EE later means the client stores
  ciphertext in `text`; the rules do not change.
- Push notifications to devices (FCM) and presence ("is the recipient viewing this chat"): Notification stores
  `NEW_MESSAGE` and the client polls the unread count.
- A per-user send rate limit, and re-checking the match on each send (it is checked when a conversation opens).
- Unread counts are computed by the client from `reads/{uid}.lastReadAt`.

## Consequences

Much less server code than our own WebSocket layer, and realtime delivery, reconnect and offline reading that we
do not have to test ourselves. Sending needs Messaging to be up (no offline queue for sends). In exchange: a
Firebase project and service-account secret to manage, a vendor dependency and cost model, security that lives
in rules rather than Java, and message data outside our infrastructure (no shared backups, Flyway or local
PostgreSQL). Existing conversations stay open after a match ends; revoking access would mean removing the member
from the Firestore room.
