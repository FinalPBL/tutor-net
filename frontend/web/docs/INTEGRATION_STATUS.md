# FE–BE integration status (13 microservices)

As of 2026-11-30 · branch `integration/fe-be-v2`. The service inventory comes from
`services/README.md`; Backend problems are listed in [BACKEND_ISSUES.md](BACKEND_ISSUES.md).

**Status legend**

| Status | Meaning |
|---|---|
| **INTEGRATED & VERIFIED** | FE calls the real API and the Selenium E2E cases for it passed against the real service (local stack via the local edge unless stated) |
| **INTEGRATED BUT UNVERIFIED** | FE calls the real API, but no passing E2E run against the real service backs it yet |
| **MOCK** | The screen exists but reads or writes FE mock data (`*Store`, `*Api` mocks) |
| **BLOCKED** | Needs a Backend service, route or contract that does not exist yet |
| **NOT IMPLEMENTED** | The Backend API exists, but the FE does not call it yet |

Gateway (BE-019) and AWS runtime paths are not verified for any service: every
"VERIFIED" below means the local stack only.

Base URL: one `VITE_API_URL` for all services, with a single shared Axios client
(`src/shared/api/client.js`). Gateway route coverage now includes Identity, Profile,
Skill, Marketplace and the other active service contracts. The AWS activation overlay
is intentionally dormant until real AWS values and secrets are supplied.

| # | Service | BE source | FE status | FE today | Notes |
|---|---|---|---|---|---|
| 01 | identity-service | Yes | **INTEGRATED & VERIFIED** (local; Gateway routes verified) | Register, login, verification, resend, forgot and reset password, refresh, logout, **change password, signed-in sessions (sign out one / everywhere)**; UI roles from the JWT | AWS HTTPS execution pending. Change username/email, Google and disable account: NOT IMPLEMENTED (no UI yet). [Details](integration/identity-service.md) |
| 02 | profile-service | Yes | **Learner Profile integrated** (local, via local edge); Tutor deferred | My Profile (email from Identity `users/me`), Personal Information, Learner completion, avatar upload/remove, Education CRUD, locations | No mock or fallback; disabled unsupported fields (BE-013); signed avatar URLs (BE-018); Gateway routes configured on `dev`, runtime verification pending (BE-019); plausibility gaps (BE-020); Tutor blocked (BE-012). [Details](integration/profile-service.md) |
| 03 | skill-service | Yes | Catalog reads: **INTEGRATED & VERIFIED** (2026-11-30); other screens: MOCK (FE constants) | Create Tutor Request and My Requests read subjects and grades (`GET /api/v1/subjects`, `/grades`); inactive subjects show "(no longer offered)" | Marketplace → Skill gRPC (mTLS) verified locally; catalog is empty until an ADMIN creates it (BE-025) |
| 04 | social-graph-service | No | BLOCKED (screen: MOCK) | My Network uses mock data | Service not instantiated |
| 05 | social-content-service | Yes | **INTEGRATED & VERIFIED** (local, 2026-11-30) | Home feed posts, composer (text + one image), likes, comments, delete own post | Author names only from public learner profiles (contract gap); PDF/visibility disabled; follow needs Social Graph (not in this build). [Details](integration/social-content-service.md) |
| 06 | marketplace-service | Yes | **INTEGRATED & VERIFIED** (local, 2026-11-30): create, My Requests, edit, close, Find Requests, detail, offers, accept/reject, learning relationships; Home feed cards: MOCK | All public Marketplace endpoints except `/internal`; UI roles and account mode from the JWT `roles` claim | Budget/rate, withdraw, poster/applicant info: BLOCKED (BE-024); Home/Search need opportunity events (BE-023). [Details](integration/marketplace-service.md) |
| 07 | scheduling-service | No | BLOCKED | No scheduling UI | Service not instantiated |
| 08 | messaging-service | No | BLOCKED (screen: MOCK) | Messaging pages use mock data | Service not instantiated |
| 09 | review-service | No | BLOCKED (screen: MOCK) | Ratings are sample data | Service not instantiated |
| 10 | notification-service | Yes | **BLOCKED** (BE-027); FE API layer ready | Notifications page and badge: MOCK (sample inbox) | Every Identity token is rejected with 401. [Details](integration/notification-service.md) |
| 11 | subscription-service | No | BLOCKED (screen: MOCK) | No request quota enforced (SRS BR-12 undefined) | Service not instantiated |
| 12 | search-service | No | BLOCKED (screen: MOCK) | Find Tutors and Find Requests filter locally | Service not instantiated |
| 13 | feed-service | No | BLOCKED (screen: MOCK) | Home feed uses mock data | Service not instantiated |

Summary: 2 of 13 integrated (Identity, Marketplace), 2 partly integrated (Profile: Learner; Skill: catalog reads), 9 blocked (no BE service). AWS runtime execution and demo seeding remain cloud-authorized work, not local FE acceptance.

Multi-service local environment: `VITE_API_URL` points at the local edge
(`scripts/local-edge.mjs`, 127.0.0.1:8090), which routes exact contract paths to Identity
(`:8081`), Profile (`:8083`), Marketplace (`:8084`) and Skill catalog reads (`:8085`) and
denies everything else. Runbook:
[local-environment.md](integration/local-environment.md). Production target: the API Gateway.

Latest local acceptance (2026-11-30, Identity/Skill/Marketplace built from HEAD `82ad3b4`,
Profile from `332b60d^` because of BE-021): Selenium `RUN-20261130-123836` 80/81 PASS (REG-018
flaky, re-run `RUN-20261130-125248` 20/20 PASS); Vitest with Chrome 914 PASS, 2 pre-existing
FAIL (also failing on clean HEAD). Details: [marketplace-service.md](integration/marketplace-service.md#phase-2c1--my-requests-2026-11-30).
