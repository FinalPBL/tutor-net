# Phase 1 Service Route Registry

## Status

**Proposed allowlist for the accepted Phase 1 gateway design.** No route is enabled by this document alone. Unknown targets, unresolved contracts, and unapproved hosts remain disabled until ADR 0002 live-activation gates pass.

Phase 1 implements this registry pattern through validated `gateway.routes` configuration. No production entry is enabled. Each candidate still needs Identity, scope/relay, quota, CORS, network and runtime approvals. Controlled tests register loopback fixtures only.

## Purpose and security boundary

The gateway proxies only routes listed here. Clients cannot select a target URI, Kubernetes Service, namespace, scheme, or port. Reject arbitrary forward-proxy behavior and never expose PostgreSQL, PgBouncer, Redis, Kafka, MinIO, Argo CD, Kubernetes API, actuator administration, or other data/management endpoints through public application routes.

Kubernetes targets use Service DNS, not ClusterIP, node IP, localhost, or host-machine addresses. Every enabled route requires a matching Service, owner, stable contract, and NetworkPolicy evidence.

This registry reflects current repository evidence from the merged Identity, Profile,
Skill and Marketplace sources. Candidate rows are source-contract inventory only;
they are not runtime activation. Runtime activation still requires the target Service,
NetworkPolicy, issuer/audience/JWKS, quota, relay and operational gates from ADR 0002.

## Host and trust model

| Hop | Role | Trust rule | Evidence/state |
|---|---|---|---|
| Client → VM1 | Public edge | TLS/client headers untrusted until validated | VM1 TLS ownership unresolved |
| VM1 → VM2 Traefik | Edge-to-cluster | Trust forwarded headers only from approved VM1 range | Current HAProxy TCP pass-through to `30080/30443` |
| Traefik → gateway | Cluster ingress | Namespace-labeled ingress; port 8080 convention | Staging selector labels require render verification |
| Gateway → backend | Internal proxy | Static target and Kubernetes DNS only | Profile Service ClusterIP base exists |
| Gateway → VM3 | Data dependency | Explicit egress/firewall/TLS/auth; never client-selected | VM3 contract unresolved |

## Route classes

| Class | Meaning | Auth | Rate-limit outage | Retry |
|---|---|---|---|---|
| `public-read` | Public bounded read | None unless contract says otherwise | Fail open only for approved reads | None unless safe/idempotent proven |
| `user-read` | Authenticated read | JWT + scope/role | Fail closed | Bounded safe retry only if approved |
| `user-mutation` | User create/update/delete | JWT + scope/role | Fail closed | No default retry |
| `upload` | Multipart/object upload | JWT + scope/role | Fail closed | Never automatic retry |
| `admin` | Administrative operation | JWT + ADMIN | Fail closed | No automatic retry |
| `internal` | Service-to-service | Approved service identity/scope | Fail closed | Per-contract only |
| `stream` | WebSocket/SSE/long-lived | JWT or explicit public contract | Fail closed unless approved exception | Never retry established stream |
| `health` | Gateway/workload health | Liveness/startup public; readiness explicit | Exempt | None |

## Phase 1 route entries

### Profile Service

Current target convention:

```text
http://profile-service.tutornet-staging.svc.cluster.local:8080
```

Provisional until Profile is included in Argo and Service/NetworkPolicy rendering passes.

| Route ID | External path/method | Class | Auth contract | State |
|---|---|---|---|---|
| `profile-me-read` | `GET /api/v1/profiles/me` | `user-read` | JWT; Profile authorization | Candidate |
| `profile-me-update` | `PATCH /api/v1/profiles/me` | `user-mutation` | JWT; owner; merge-patch JSON | Candidate |
| `profile-public-tutor` | `GET /api/v1/tutors/{userId}` | `public-read` | Public per Profile OpenAPI | Candidate |
| `profile-public-learner` | `GET /api/v1/learners/{userId}` | `user-read` | JWT per current contract | Candidate |
| `profile-locations-list` | `GET /api/v1/locations` | `public-read` | Public per Profile OpenAPI | Candidate |
| `profile-location-read` | `GET /api/v1/locations/{id}` | `public-read` | Public per Profile OpenAPI | Candidate |
| `profile-education-collection` | `GET/POST /api/v1/profiles/me/educations` | `user-read` / `user-mutation` | JWT; owner | Candidate |
| `profile-education-item` | `GET/PATCH/DELETE /api/v1/profiles/me/educations/{id}` | `user-read` / `user-mutation` | JWT; owner; merge patch | Candidate |
| `profile-experience-collection` | `GET/POST /api/v1/profiles/me/tutor/experiences` | `user-read` / `user-mutation` | JWT; tutor owner | Candidate |
| `profile-experience-item` | `GET/PATCH/DELETE /api/v1/profiles/me/tutor/experiences/{id}` | `user-read` / `user-mutation` | JWT; tutor owner; merge patch | Candidate |
| `profile-rates` | `GET /api/v1/profiles/me/tutor/rates` | `user-read` | JWT; tutor owner | Candidate |
| `profile-rate-item` | `PUT/DELETE /api/v1/profiles/me/tutor/rates/{billingUnit}` | `user-mutation` | JWT; tutor owner; JSON PUT | Candidate |
| `profile-teaching-areas` | `GET/PUT /api/v1/profiles/me/tutor/teaching-areas` | `user-read` / `user-mutation` | JWT; tutor owner; JSON PUT | Candidate |
| `profile-certificates-collection` | `GET/POST /api/v1/profiles/me/tutor/certificates` | `user-read` / `upload` | JWT; tutor owner; POST multipart | Candidate |
| `profile-certificate-item` | `GET/PATCH/DELETE /api/v1/profiles/me/tutor/certificates/{id}` | `user-read` / `user-mutation` | JWT; tutor owner; merge patch | Candidate |
| `profile-certificate-file` | `PUT /api/v1/profiles/me/tutor/certificates/{id}/file` | `upload` | JWT; tutor owner; multipart | Candidate |
| `profile-certificate-file-public` | `GET /api/v1/tutors/{userId}/certificates/{id}/file` | `public-read` | Public contract requires confirmation | Candidate |
| `profile-avatar-upload` | `PUT /api/v1/profiles/me/avatar` | `upload` | JWT; owner; multipart | Candidate |
| `profile-avatar-delete` | `DELETE /api/v1/profiles/me/avatar` | `user-mutation` | JWT; owner | Candidate |
| `profile-avatar-public` | `GET /api/v1/profiles/{userId}/avatar` | `public-read` | Public contract requires confirmation | Candidate |
| `profile-client-logs` | `POST /api/v1/client-logs/batch` | `user-mutation` | Canonical public ingress to Profile; validated bearer relay; 30 requests/minute edge quota plus Profile actor/IP limiter; direct service copies remain internal | Canonical |
| `profile-admin-certificates` | `GET /api/v1/admin/certificates[/{id}]` | `admin` | JWT + ADMIN | Candidate |
| `profile-admin-certificate-verify` | `POST /api/v1/admin/certificates/{id}/verification` | `admin` | JWT + ADMIN; JSON | Candidate |
| `profile-admin-profiles` | `GET /api/v1/admin/profiles[/{userId}]` | `admin` | JWT + ADMIN | Candidate |
| `profile-admin-tutor-verify` | `POST /api/v1/admin/tutors/{userId}/verification` | `admin` | JWT + ADMIN; JSON | Candidate |
| `profile-internal-read` | `GET /internal/v1/profiles/{userId}` | `internal` | Service identity + `profile.projection.read`; private only | Explicit deny |

**Evidence:** controller mappings under `services/profile-service/src/main/java/com/tutornet/profile/adapter/in/web/`, `services/profile-service/docs/openapi.json`, `ProfileSecurityConfiguration.java`, and `application.yml`.

### Identity — merged source contract, runtime disabled

Identity is the token issuer. It does not expose `/oauth2/token`. Its public
authentication controller exposes the three approved anonymous POST routes below;
logout, verification, password-reset and account/admin routes remain unregistered
at the Gateway. Identity access tokens are RS256 JWTs with `typ=at+jwt`, UUID
`sub`, `sid`, positive numeric `auth_version`, `roles`, `iss`, `aud`, `iat`, `nbf`
and `exp`. The JWKS endpoint is public read-only metadata. The access-context
endpoint is Basic-authenticated service-to-service traffic and must never be
exposed through the public Gateway.

| Route ID | External path/method | Auth / relay | State |
|---|---|---|---|
| `identity-register` | `POST /api/v1/auth/register` | Anonymous; no relay; Identity rate limit | Candidate; public POST allowlist |
| `identity-login` | `POST /api/v1/auth/login` | Anonymous; no relay; Identity rate limit | Candidate; public POST allowlist |
| `identity-refresh` | `POST /api/v1/auth/token/refresh` | Anonymous; no relay; Identity rate limit | Candidate; public POST allowlist |
| `identity-jwks` | `GET /.well-known/jwks.json` | Anonymous; no relay | Candidate; metadata only |
| `identity-access-context` | `GET /internal/v1/users/{userId}/access-context` | Service Basic auth; never relay/public | Explicit deny; private Identity integration |
| `identity-oauth2-token` | `POST /oauth2/token` | — | Explicit deny; not a real Identity endpoint |

### Profile, Skill and Marketplace — source-verified backend candidates

For user-facing backend routes, the Gateway validates the Identity access token
and an approved route may relay that same validated bearer token. No OAuth scope is
invented: role policy uses Identity's plain `roles` claim (`ROLE_TUTOR`,
`ROLE_LEARNER`, `ROLE_ADMIN`) where the backend enforces a role. Internal routes
remain private and are not relayed through the public edge.

#### JWT timestamp interoperability gate

The Gateway applies a fixed 30-second timestamp skew. Identity currently uses
zero skew, while Profile delegates to Spring Security's default timestamp
validator. A token accepted by the Gateway can therefore still receive a
downstream `401` when `iat`, `nbf` or `exp` falls inside the Gateway allowance
but outside the consumer allowance. This is an HTTP authentication
interoperability failure, not a safe way to extend token lifetime.

The preferred release policy is zero skew for every consumer with synchronized
NTP clocks. If an operational decision requires non-zero skew, the exact same
bounded value must be configured and tested across Identity, Gateway and every
resource service. The activation gate is a shared boundary matrix at `-31`,
`-30`, `0`, `+30` and `+31` seconds for `iat`, `nbf` and `exp`; all consumers
must return the same accept/reject result. Gateway-only coverage does not clear
this gate.

| Service | Source-verified route families | Backend auth/role contract | Gateway state |
|---|---|---|---|
| Profile | `/api/v1/profiles/me/**`, `/api/v1/tutors/**`, `/api/v1/learners/**`, `/api/v1/locations/**`, `/api/v1/client-logs/batch` | JWT for protected operations; owner checks use UUID `sub`; public GETs are explicit; admin controllers require ADMIN | Candidate; relay only on approved protected rows |
| Profile | `/internal/v1/profiles/{userId}` | Private service identity; not public | Explicit deny |
| Skill | `/api/v1/tutors/{tutorUserId}/teaching-pairs`, `/capabilities`, `/skills` | JWT; ADMIN or TUTOR whose UUID path matches `sub` | Candidate; relay; TUTOR/ADMIN policy |
| Skill | `/api/v1/skills/**`, `/api/v1/subjects/**`, `/api/v1/grades/**` | JWT; mutating endpoints require ADMIN; reads are authenticated by service policy | Candidate; relay; ADMIN on mutations |
| Marketplace | `/api/v1/opportunities/**`, `/api/v1/offers/**`, `/api/v1/learning-relationships/mine` | JWT; learner/tutor checks use Identity UUID `sub` and `roles` | Candidate; relay; LEARNER/TUTOR per operation |
| Marketplace | `/internal/v1/chat-eligibility` | Private service call; not public | Explicit deny |
| AI Matching | `POST /api/v1/ai/assistant/tutor-recommendations` | Validated JWT; LEARNER plus exact `ai.assistant.recommend` scope; validated bearer relay; no-store; 8 KiB body ceiling | Disabled until Identity scope and Matching Service readiness are verified; 30/min quota and 30s timeout are proposals pending route-owner approval |

### Frontend — disabled

`frontend/web` has no web build, container, Service, hostname, or cache contract. Do not invent a target. Add a route after the frontend owner publishes an artifact and deployment contract.

## Explicit denies

Reject absolute-form proxy targets; route parameters that alter host/scheme/namespace/service/port; Kubernetes API, Argo, Traefik dashboard, actuator, metrics, debug, and admin paths unless separately private; all VM3 endpoints; localhost/loopback/link-local/node/ClusterIP/host IP/arbitrary private-IP targets; unregistered hosts/methods/paths/content-types/WebSocket/SSE channels; public Identity token/access-context endpoints; and gateway forwarding loops.

## Required fields before enablement

Each entry must specify owner; external host/path/method; target Service DNS/namespace/port/path; contract/version; issuer/audience/scopes/roles/relay; CORS origins; rate class/key/window/quota/outage policy; timeout/retry/circuit/bulkhead; size/stream limits; observability/error mapping; NetworkPolicy/firewall evidence; controlled tests; and rollback/disable procedure.

## Acceptance checklist

- [ ] Every enabled route maps to one approved Service DNS target.
- [ ] No route is an arbitrary forward proxy.
- [ ] Route classes and auth are explicit.
- [ ] Identity/frontend unknowns remain disabled.
- [ ] Profile entries match service-owned contracts/security.
- [ ] Route-specific rate, resilience, CORS, and limits are complete.
- [ ] VM2/VM3 network evidence exists.
- [ ] Controlled tests cover allow/deny, auth, CORS, headers, uploads, streams, failures, and log redaction.
- [ ] Registry/trust-boundary changes are reviewed and versioned.

## Related documents

- [`../adr/0002-spring-cloud-api-gateway.md`](../adr/0002-spring-cloud-api-gateway.md)
- [`inventory-vm2.md`](inventory-vm2.md)
- [`sliding-window-rate-limit.md`](sliding-window-rate-limit.md)
- [`safe-cleanup-plan.md`](safe-cleanup-plan.md)
