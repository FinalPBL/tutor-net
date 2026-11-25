# ADR 0004 — Identity authentication checks and email delivery

Date: 2026-11-04. Status: Accepted for the requested Identity hardening implementation.
Scope: Identity only; supersedes the synchronous SMTP and permission/session details
of ADR 0003. No Gateway, Profile, shared database or deployment change.

## Decision

- Retain DB-backed JWT session validation on every protected Identity request.
  Signature verification alone cannot implement immediate logout/password-change/
  account-lock revocation. `sessionActive` remains a non-locking indexed query;
  no cache or stale authorization window is introduced. DB outage fails closed.
  This costs a DB round trip and couples authentication availability to PostgreSQL.
  The guarantee applies to subsequent requests at Identity, not already-running
  operations or JWT consumers. Profile's expiry/revocation limitations in ADR 0003 remain.
- Read-only account operations use non-locking reads and read-only transactions.
  Writes keep user-row locks; administrative writes retain the shared advisory lock
  and last-admin invariant. Reads observe committed state, not a global serialized
  snapshot. Permission changes take effect on the next authorization check without
  revoking every member's session; role membership changes still invalidate sessions.
- Apply bounded per-instance IP/scope quotas before password/token work: 20 attempts
  per minute for login/Google/confirmation, 5 for registration/reset-request/resend;
  aliases share buckets. At most 10,000 buckets and 1,000 attempts per minute total.
  Reject with 429/Retry-After and the existing ProblemDetail envelope. Do not trust
  raw forwarded headers. This is baseline protection, not a distributed abuse system;
  NAT clients share quotas, replicas multiply capacity, and restarts reset counters.
- First-party service secrets may use `{sha256}` plus a lowercase hex digest of a
  cryptographically random 32-byte base64url secret. Compare digests in constant time.
  This replaces repeated BCrypt work for machine credentials without caching them.
  Human passwords remain BCrypt cost 12. Existing BCrypt service hashes remain
  supported for a coordinated migration; they retain their previous per-request cost.
  Basic auth, HTTPS outside loopback, and internal network restrictions remain required.
- Verify Google signatures/remote keys before entering the transactional lifecycle port.
  Account ownership and permissions are rechecked inside the transaction before mutation.
- A valid password-reset email token also proves mailbox ownership. Reset changes
  the password, verifies the LOCAL email, revokes sessions and consumes actions atomically.
- Email-change TTL is configurable (default 30m). Token cleanup deletes bounded batches
  after expiry, never consumed-but-unexpired refresh tokens needed for replay detection.

## Email delivery and capability selection

EXTEND existing IdentityMail port, COMPOSE JDBC transactions, Clock, IdGenerator,
JobRunner and scheduling. The existing generic outbox publishes Kafka envelopes;
it cannot deliver SMTP or protect action secrets. CREATE a service-owned encrypted
SMTP spool (`identity_mail_deliveries`), not a generic messaging service. No optional
Kafka, platform Outbox, Inbox, Cache or Idempotency capability is enabled.

Enqueue in the same transaction as the account/action token. Store recipient,
purpose and raw token only as AES-256-GCM ciphertext with random nonce and row-ID
associated data; token tables continue storing SHA-256 only. The encryption key is
external and required when Identity authentication is enabled. Never log payloads,
keys, tokens or SMTP errors containing addresses.

A worker claims one message with SKIP LOCKED and a 120s lease in a short transaction,
sends SMTP outside all transactions, then acknowledges using the claim ID. Failed
SMTP is retried with bounded exponential delay (10–300s), only until token expiry.
Crashes after send before acknowledgement can duplicate email; delivery is not
exactly once. Expired payloads are deleted in bounded batches. Stale workers cannot
acknowledge/retry another claim. A poison ciphertext/key mismatch fails visibly and
requires operator repair; it is not silently discarded.

HTTP success means the database accepted the request, not that SMTP delivered mail.
Unknown/ineligible recovery addresses still return generic 202. SMTP latency is
removed from request timing; database differences and the explicit registration 409
remain, so this is not a constant-time or complete anti-enumeration claim.
A later token replacement may make queued/received links stale; confirmation still
checks purpose, auth_version, expiry and consumption.

## Operations

V19 adds email-change expiry index; V20 adds the mail spool. Supply a stable external
32-byte mail encryption key before starting the new app. Back up that key separately
from the DB and retain it across restarts. For key rotation, stop enqueueing new mail,
drain the queue, then replace the key on all instances together. Do not rotate with
pending ciphertext unless it is explicitly re-encrypted with a separate reviewed tool.
Metrics/logs do not yet constitute production alerting: monitor pending count,
oldest available_at, attempts, worker failures and expiry loss. SMTP socket timeouts
must remain below the lease. Live Google, external SMTP and load testing remain separate.
