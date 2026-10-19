# TutorNET Identity Service

Identity implements the **24 selected TARGET operations**: LOCAL authentication,
account security, sessions, admin account management, fixed-role assignments and
Profile access-context. All 24 were exercised locally on 2026-10-19. The full
45-operation scope, reliable provision publishing and production hardening remain
incomplete. See [implemented APIs](docs/identity/api-identify.md),
[local runbook](docs/identity/local-runtime.md) and
[account/integration ADR](../../docs/adr/0003-identity-account-management-and-profile-access.md).

| Phase | State |
| --- | --- |
| 1 — Project Foundation | Instantiated from the workspace script; platform facilities reused |
| 2 — Identity Data Model | Service-owned users, accounts, identifiers and password credentials |
| 3 — Role & Permission | Fixed-role admin APIs, audited assignment/revocation and last-admin guard; registration LEARNER only |
| 4 — Authentication | Register/login, BCrypt, RS256, public JWKS and protected `/me` |
| 5 — Refresh Token | Persistent hashed tokens, atomic rotation, reuse detection and logout |
| 6 — Verification / Password Reset | SMTP delivery, expiring one-time tokens, reset revocation |
| 7 — Outbox | Not enabled or implemented for Identity |
| 8 — Testing & Hardening | Functional/security regression tests included; production hardening remains |

## API scope and next steps

See [phân tích 45 API và lộ trình đề xuất](../../../Identify-Service/docs/api-scope-and-roadmap.md) for
service ownership, per-API recommendations, implementation structure and remaining phases.
The scope recommendation is a proposal; it does not change runtime behavior.

## Run

Requires Java 21+, PostgreSQL and an SMTP server. Authentication defaults to disabled
(DENY_ALL outside health); activate it only with the configuration below. No secrets
or signing keys are generated automatically at application startup.

```bash
cd services/identity-service
./scripts/generate-local-keys.sh
cp .env.example .env
# Edit .env with this service's PostgreSQL database, SMTP and client URLs.
set -a
source .env
set +a
./mvnw spring-boot:run
```

`.env` is a shell file: quote values appropriately and source only your own local file.
Use a fresh database owned exclusively by Identity. The standalone project's V1–V3
history is **not** compatible with these migration numbers. Do not reset, baseline,
repair or point this service at an existing database to bypass validation.

SMTP must be reachable. For a local mail sink use `SMTP_AUTH=false` and loopback;
for an authenticated SMTP server configure credentials and `SMTP_STARTTLS=true`.
The client URLs must be HTTPS outside loopback. Verification/reset email links carry
`#token=...`; the client reads the fragment and submits it in the JSON confirm request.
This backend change does not implement frontend verification/reset screens.

## API

[OpenAPI](docs/identity/openapi.yaml) · [Behavior and security](docs/identity/authentication.md)

Base: `/api/v1/auth`. JSON requests, camelCase fields, RFC 9457 error responses.

| Method / path | Input | Success |
| --- | --- | --- |
| POST `/register` | `email`, `password` | 201 `userId`, `accountId`; sends verification mail |
| POST `/login` | `email`, `password` | 200 `accessToken`, `refreshToken`, `tokenType`, `expiresIn` |
| POST `/refresh` | `refreshToken` | 200 replacement access/refresh pair |
| POST `/logout` | `refreshToken` | 204; revokes its session family |
| POST `/verification/request` | `email` | 202, generic empty response |
| POST `/verification/confirm` | `token` | 204 |
| POST `/password/reset/request` | `email` | 202, generic empty response |
| POST `/password/reset/confirm` | `token`, `password` | 204; invalidates all prior sessions |
| GET `/me` | Bearer access JWT | 200 `userId`, `email`, `roles` |
| GET `/.well-known/jwks.json` (root path) | None | Public RSA signing key only |

Email verification is required before login. Default registration role is LEARNER;
clients cannot self-assign ADMIN/TUTOR. Passwords retain the standalone policy:
NFC normalization, at least 15 Unicode code points, at most 72 UTF-8 bytes, no control
characters or blank values; significant whitespace is preserved. BCrypt cost is 12.

## Verification

```bash
./mvnw -B -ntp clean verify
```

Docker is required for PostgreSQL integration tests. Tests cover migrations, HTTP
flows, concurrency, token replay/revocation, invalid JWT claims/signatures, SMTP
transport to a local test server, domain policy and inherited platform behavior.
No production mailbox is used. Coverage remains at least 60%; ArchUnit is unchanged.
See [verification evidence](docs/identity/verification.md) for the last executed gate.

## Boundaries

Domain is pure Java; the transactional application proxy wraps use cases, and the
JDBC adapter uses the inherited DataSource and transaction manager. IDs come from
`IdGenerator`, timestamps from the shared Clock, errors from `ApiProblemFactory`.
Business Flyway files live in `db/migration/identity`; core/optional platform migrations
retain their existing ownership. Authentication tokens are business state, not the
platform REST idempotency capability.

The standalone Identify-Service remains a reference only. No data import, production
deployment, Profile/Gateway integration, Kafka or optional capability enablement is
part of Phases 4–6. Phase 8 still needs distributed request limits, expired-token
retention cleanup, key rotation operations and capacity/security review before rollout.
