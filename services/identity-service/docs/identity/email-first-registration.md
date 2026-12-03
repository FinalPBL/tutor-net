# Email-first registration (API contract 2.0.0)

Implemented scope: replace password-before-verification registration and remove
email-existence disclosure from the public registration response. Classification:
EXTEND existing AuthOperations, IdentityStore, encrypted SMTP queue and outbox.
See [ADR 0006](../../../../docs/adr/0006-identity-email-first-registration.md)
for the system-level contract decision.

## Client flow

1. POST `/api/v1/auth/register` with `{ "email": "owner@example.test" }`.
   A valid request returns **202 with an empty body**, for new, pending, verified,
   Google-only and ineligible accounts. No user/account ID or token is returned.
   Legacy extra `password` fields are ignored and never persisted.
2. Show a generic check-email screen. An eligible address receives a registration
   link at the configured verification URL, with the token in the URL fragment.
   An existing/ineligible account receives login/recovery guidance, without a token.
3. Reading/opening the link does not activate anything. The client collects a new
   password and POSTs `{ "token": "…", "password": "…" }` to
   `/api/v1/auth/registrations/complete`. Never put passwords or tokens in logs,
   analytics, query strings or persistent client storage.
4. Completion returns **200** with `{ "userId": "…", "accountId": "…" }`.
   The account is ACTIVE, email-verified and LEARNER. Log in separately.

Password policy is unchanged (NFC, at least 15 code points, at most 72 UTF-8 bytes).
Invalid email/password returns 400. Invalid, expired, consumed or legacy verification
tokens return 400 INVALID_TOKEN. An email acquired by a verified/Google account in
the meantime cannot be overwritten; completion returns 409 EMAIL_EXISTS. This is
only observable by a party holding a mailed registration token, not by register.
IP/instance quotas return 429 with Retry-After. DB failures may fail the request;
202 does not promise SMTP delivery.

`/auth/verification/request` and `/auth/email-verifications/resend` are aliases of
the email-first request. `/auth/verification/confirm` and
`/auth/email-verifications/confirm` are retired: token-only requests always fail
with 400 INVALID_TOKEN. Clients must request a fresh link and choose a password.

## Persistence, cooldown and races

V21 adds `identity_pending_registrations` without a users FK. It contains normalized
email, SHA-256 token hash, creation/expiry timestamps and consumed status. Tokens
reuse the existing random 256-bit generator; raw values are stored only inside the
AES-GCM mail spool. Registration TTL reuses `identity.auth.verification-ttl`.

A database advisory lock per normalized email serializes requests across instances.
All account states share a 60-second mail cooldown, with empty 202 on suppression.
After cooldown, a new link does not invalidate earlier unexpired links: a third
party cannot keep cancelling the owner's link. Successful completion consumes all
links for that email. Expired rows are removed by the existing token cleanup job.

The request uses the same token generation, intent insert and encrypted-mail enqueue
path for eligible and existing accounts; only mail content differs. This removes the
explicit 201/409/body oracle. It is not a constant-time implementation or a claim
that all statistical timing side channels have been eliminated.

Completion hashes the chosen password before taking registration/user locks. Lock
order is email advisory lock, registration row, user row. Account creation or legacy
recovery, verification, token consumption and optional user.created outbox insert
commit together. Failure rolls them all back. No SMTP or Kafka call occurs inside
this transaction. Database email uniqueness resolves races with Google creation or
email changes; accounts are never automatically merged. Pending registration alone
does not reserve an email against Google login.

## Legacy accounts and rollout

V21 consumes all outstanding VERIFY_EMAIL action tokens. New code also rejects
legacy token-only confirmation unconditionally, including queued mail from before
migration. A new registration request never replaces an existing password.

An ACTIVE unverified LOCAL account with no non-LOCAL provider, non-LEARNER role,
audit history or pending email change may complete using a fresh mailed token.
It keeps its userId/accountId (and existing Profile reference), receives the owner's
new password, loses any preselected username and old sessions/action tokens, then
becomes verified. It does not emit another user.created. Other existing accounts use
login/recovery. A password reset token already proves mailbox possession and still
requires a newly chosen password.

Deploy with authentication writes drained and all old Identity replicas stopped;
apply V21 and start only the new version. Do not run old and new registration code
concurrently, or roll back to the vulnerable binary. Coordinate client and edge
routing for POST `/api/v1/auth/registrations/complete` before reopening registration.
This change does not deploy or modify gateway/infrastructure configuration.

Existing unverified-user cleanup remains for legacy data. Existing orphan Profiles
and lifecycle delete/disable synchronization are separate work: this change prevents
new registration-only Profiles but does not repair old ones. Provisioning remains
opt-in; no capability is enabled implicitly and no backfill is claimed.

## Consumers and verification

The service OpenAPI, published v2 snapshot, Postman collection, local smoke scripts
and Identity–Profile E2E harness use this flow. The frontend currently has mock
registration/verification screens in this branch: it must implement the above flow
before production rollout; frontend/backend end-to-end acceptance is not claimed.

Regression coverage includes both attacker/owner request orders, legacy tokens and
credential recovery, identical registration status/body, known-email cooldown,
SMTP retry without premature user creation, expiry, single use, multiple valid
links racing, Google/LOCAL races, rollback and exactly one outbox record per new user.
See verification.md for actual command results; updated scripts are not evidence
that the external stack or frontend has been exercised.
