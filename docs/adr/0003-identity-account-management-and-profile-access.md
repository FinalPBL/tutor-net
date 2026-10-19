# ADR 0003 — Identity account management and Profile access context

Date: 2026-10-19. Status: implementation decision for the user-authorized 24-operation scope and local deployment.

## Scope and reuse

EXTEND Identity's existing LOCAL authentication, hashed refresh/action tokens, transaction proxy and JDBC store. COMPOSE inherited Clock, IdGenerator, ProblemDetail, BCrypt and Spring Security. No new generic platform capability, shared domain JAR, gateway or production deployment.

Implement TARGET 01–05, 07–12, 21, 23, 25, 27–30, 35, 36, 39–41, 45. Keep existing auth routes as aliases. Fixed ADMIN/TUTOR/LEARNER assignments; TUTOR assignment does not approve Profile certificates. Registration remains LEARNER only.

## Account and administrator policy

Password change requires current password and revokes all sessions, including current. Session IDs are refresh family IDs; active-family lists do not expose hashes, raw tokens or invented device metadata. Unknown/foreign family returns 404. Repeated revocation of a known owned family is harmless while caller remains authenticated.

Admin use cases re-check active session and stored ADMIN assignment inside the transaction. A service-owned guard row serializes admin operations before user locks; lock ordering protects the final active, verified administrator from concurrent removal/locking. DISABLED is not changed by lock/unlock. Unlock never restores revoked tokens. Role/state changes increment auth_version and row_version, revoke sessions and invalidate action tokens. Audit records commit with mutations. Reasons are required, up to 500 characters; never put passwords/tokens in reasons.

Initial admin is assigned only through the explicit database-owner `scripts/bootstrap-admin.sql`, to an already verified active LOCAL user, while no ADMIN assignment exists. There is no public admin creation API and no default admin password.

## Profile integration

For this scope, Profile calls API-45 directly with a dedicated HTTP Basic credential. Identity stores only a BCrypt cost-12 hash configured externally; it allows profile-service only on GET access-context. User bearer tokens cannot authorize this endpoint. Identity integration defaults disabled. HTTPS is required outside loopback; Profile's basic mode refuses remote plaintext URLs. Deployment must also restrict internal ingress and terminate TLS. Rotating credential requires coordinated configuration rollout; no OAuth token issuer is added.

Profile retains legacy client-credentials mode for existing local mocks; real integration explicitly selects basic. This supersedes the previously proposed `/oauth2/token` exchange for the real Identity integration. It is not an OAuth2 implementation.

Response: userId UUID, roles string array, accountEnabled boolean (ACTIVE and verified), version nonnegative row_version. Version changes on verification, password, state or role changes; it is not auth_version and does not represent session revocation. Missing user: 404. Profile treats 404 as disabled; invalid response, timeout or dependency failure is 503 and never grants access. No automatic retry/cache.

User JWT audience remains tutornet-api; real Profile integration explicitly configures that audience and Identity issuer/JWKS. Legacy mock audience remains configurable. Identity enforces session revocation at authentication; Profile enforces current user roles/status through access-context but does not inspect sid. Therefore logout/password change at Identity can leave an already-issued JWT usable at Profile until expiry (default 10 minutes, plus consumer clock skew). No claim of immediate global revocation is made.

## Provision and delivery boundary

API-45 does not create a Profile. Reliable identity.user.provisioned publishing, fullName/onboarding ownership and Outbox delivery remain separate work; no optional Kafka/Outbox capability is silently enabled in Identity. A test fixture is not production provisioning. SMTP remains synchronous with its existing DB/email atomicity limitation. No Saga is needed for these service-local account operations.

## Verification

Service clean verify gates, real PostgreSQL HTTP/security tests, Profile adapter tests and local smoke evidence are recorded in the service verification documentation. Production hardening and rollout are not implied by local authorization.
