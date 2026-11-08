# ADR 0002 — Identity owns first-party authentication

Status: Accepted, 2026-10-13. Product decision explicitly selected by the workspace owner.

## Context

The Identity roadmap is implemented in `services/identity-service/` in this monorepo.
The standalone Identify-Service supplies the roadmap, email/password policy and schema
reference; it is not the implementation target or a runtime dependency. The previous
system direction left credential/token ownership to a future IdP decision.

## Decision

Identity owns first-party email/password credentials, RS256 access JWT issuance,
rotating opaque refresh tokens, email verification and password reset (Phases 4–6).
It is not a general OAuth/OIDC authorization server. No external IdP is introduced.

The service is instantiated with `scripts/create-service.ps1`. It retains the
monorepo's pure-Java domain, application ports, Clock, IdGenerator, ProblemDetail,
security headers and quality gates. A JDBC persistence adapter uses the inherited
DataSource/transaction manager; standalone JPA-domain exceptions are not imported.
The implementation composes existing facilities; new business code stays in Identity.

A narrowly matched Identity security chain exposes only documented authentication
operations and public signing keys. The inherited default DENY_ALL chain protects
other paths. Identity authentication is explicitly activated with complete signing
and mail configuration. Missing/invalid configuration fails startup when activated.

Default access lifetime is 10 minutes; refresh families have a 30-day absolute
lifetime. Only SHA-256 digests of cryptographically random refresh/action tokens are
stored. Refresh reuse commits family revocation even though the request fails.
Password reset increments `auth_version`, revokes all sessions and invalidates all
outstanding action tokens. Identity validates session state on protected requests.
Public registration grants only LEARNER; elevated roles cannot be selected by clients.

Verification mail lasts 24 hours; reset mail lasts 15 minutes. Tokens are single-use,
purpose-bound and replaced on resend. Requests have a 60-second per-account/purpose
cooldown and generic HTTP 202 responses. SMTP is synchronous in the transaction;
no Outbox/Kafka/Inbox/Cache/REST Idempotency capability is enabled before its phase.

## Consequences

- New business migrations V10–V13 coexist with the template's core V1. This is a
  fresh monorepo service database, not an in-place upgrade of standalone V1–V3.
  Existing databases require a separate reviewed data/history migration plan.
- Identity owns its database exclusively. No Profile entities/schema or gateway
  routes change. Profile's mock integration remains until a separate contract task.
- The JWT subject is the Identity user UUID; `sid`, `auth_version`, `roles`, `iss`,
  `aud`, `iat`, `nbf`, `exp`, `jti` are documented service claims. The issuer/audience
  are configured, not inferred from incoming headers.
- Signature-only validation in another service cannot provide immediate revocation.
  Consumer integration must explicitly choose an online state check or accept the
  short access-token lifetime; this ADR does not silently change consumer security.
- SMTP and database commits are not atomic. A crash/commit failure after mail delivery
  can leave an unusable email; the resend endpoint is the recovery mechanism. Durable
  delivery/retry belongs to Phase 7, using the platform Outbox when explicitly enabled.
- Distributed abuse controls, retention cleanup, signing-key rotation/overlap,
  load/security review and production rollout remain Phase 8/deployment work.

Implementation and API: [Identity service](../../services/identity-service/README.md).
