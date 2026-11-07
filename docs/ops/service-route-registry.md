# Phase 1 Service Route Registry

## Status

**Proposed allowlist for the accepted Phase 1 gateway design.** No route is enabled by this document alone. Unknown targets, unresolved contracts, and unapproved hosts remain disabled until ADR 0002 live-activation gates pass.

Phase 1 implements this registry pattern through validated `gateway.routes` configuration. No production entry is enabled. Each candidate still needs Identity, scope/relay, quota, CORS, network and runtime approvals. Controlled tests register loopback fixtures only.

## Purpose and security boundary

The gateway proxies only routes listed here. Clients cannot select a target URI, Kubernetes Service, namespace, scheme, or port. Reject arbitrary forward-proxy behavior and never expose PostgreSQL, PgBouncer, Redis, Kafka, MinIO, Argo CD, Kubernetes API, actuator administration, or other data/management endpoints through public application routes.

Kubernetes targets use Service DNS, not ClusterIP, node IP, localhost, or host-machine addresses. Every enabled route requires a matching Service, owner, stable contract, and NetworkPolicy evidence.

This registry reflects current repository evidence: Profile routes are known from service-owned source/OpenAPI; Identity and frontend workloads are not instantiated or contracted.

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
| `profile-client-logs` | `POST /api/v1/client-logs/batch` | `user-mutation` | Endpoint-specific actor/client policy | Candidate |
| `profile-admin-certificates` | `GET /api/v1/admin/certificates[/{id}]` | `admin` | JWT + ADMIN | Candidate |
| `profile-admin-certificate-verify` | `POST /api/v1/admin/certificates/{id}/verification` | `admin` | JWT + ADMIN; JSON | Candidate |
| `profile-admin-profiles` | `GET /api/v1/admin/profiles[/{userId}]` | `admin` | JWT + ADMIN | Candidate |
| `profile-admin-tutor-verify` | `POST /api/v1/admin/tutors/{userId}/verification` | `admin` | JWT + ADMIN; JSON | Candidate |
| `profile-internal-read` | `GET /internal/v1/profiles/{userId}` | `internal` | Service identity + `profile.projection.read`; private only | Candidate |

**Evidence:** controller mappings under `services/profile-service/src/main/java/com/tutornet/profile/adapter/in/web/`, `services/profile-service/docs/openapi.json`, `ProfileSecurityConfiguration.java`, and `application.yml`.

### Identity — disabled

Identity is not instantiated. The local proposal describes `POST /oauth2/token` and `GET /internal/v1/users/{userId}/access-context`. Neither is public: token issuance is service-credential-only and access-context is internal-only. Service DNS, issuer/JWKS, audience, scopes, and deployment are required before registration.

| Route ID | External path | State |
|---|---|---|
| `identity-public-none` | None | Required deny |
| `identity-internal-access-context` | No public route | Disabled/blocked |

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
