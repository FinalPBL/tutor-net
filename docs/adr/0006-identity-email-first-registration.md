# ADR 0006: Prove email ownership before choosing a LOCAL password

- Date: 2026-11-24
- Status: Accepted for implementation by the workspace owner; deployment pending.
- Owner: Identity Service

## Context

Registration previously persisted a chosen password before mailbox verification.
A second unauthenticated registration could replace that password. The mailbox
owner could unknowingly activate another person's credential by following the latest
verification link. Returning 201 for new accounts and 409 for verified addresses also
exposed email membership. Invalidating earlier tokens does not fix the ownership gap.

## Decision

Use email-first registration with an identical empty 202 response. Only token-proven
completion accepts a new password and creates a verified LOCAL identity. Reuse the
existing encrypted mail queue, clock, token generator/hash and transactional outbox.
Existing accounts receive private login/recovery guidance. Use a shared DB cooldown
and consume every outstanding registration token on successful completion.

This intentionally supersedes the password-at-registration / 201 / EMAIL_EXISTS
behavior in FR-ID01 and UC-ID01, the unauthenticated password replacement in BR-ID08,
and the legacy token-only verification path in FR-ID02. It does not change the no
implicit Google linking policy in FR-ID07/BR-ID09. Existing recovery, password policy,
admin protections and opt-in capability defaults remain in force.

New LOCAL user.created events move from the initial request to successful account
creation at completion. Event v1 shape is unchanged. Pending registration rows do
not reserve emails or create Profile records. Legacy recovery preserves userId and
does not duplicate creation events.

## Consequences

The HTTP contract is a breaking version 2 change; all clients must collect the initial
password after the email link. Old confirmation links are invalidated and rejected.
A coordinated cutover must stop old writers; mixed-version registration and rollback
to the old binary are unsafe. No gateway/infrastructure deployment is authorized here.

The choice removes an explicit enumeration oracle, not every possible timing side
channel. Distributed IP quotas, existing orphan Profile reconciliation, Google-only
password setup, account deletion/disable events and the other outstanding Identity
issues remain separate changes.

Implementation, rollout and client contract details live in the
[service guide](../../services/identity-service/docs/identity/email-first-registration.md).
