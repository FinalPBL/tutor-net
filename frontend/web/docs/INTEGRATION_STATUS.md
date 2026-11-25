# FE–BE integration status (13 microservices)

As of 2026-11-25 · branch `codex/final-integration`. The service inventory comes from
`services/README.md`; Backend problems are listed in [BACKEND_ISSUES.md](BACKEND_ISSUES.md).

**Status legend**

| Status | Meaning |
|---|---|
| **Integrated** | FE calls the real API, and E2E tests pass against the real service |
| **Not started** | BE source exists, but FE integration is not scheduled yet |
| **In progress** | Approved and being prepared; may be waiting on Backend issues |
| **Blocked** | No BE service exists yet; the FE uses mock data |

Base URL: one `VITE_API_URL` for all services, with a single shared Axios client
(`src/shared/api/client.js`). Gateway route coverage now includes Identity, Profile,
Skill, Marketplace and the other active service contracts. The AWS activation overlay
is intentionally dormant until real AWS values and secrets are supplied.

| # | Service | BE source | FE status | FE today | Notes |
|---|---|---|---|---|---|
| 01 | identity-service | Yes | **Integrated** (local, direct; Gateway routes verified) | Register, login, verification, resend, refresh, logout | AWS HTTPS execution pending. [Details](integration/identity-service.md) |
| 02 | profile-service | Yes | **In progress** (Learner Profile; tracked separately) | `getMyProfile()` not yet implemented; profile UI is mock | Not part of the Identity integration |
| 03 | skill-service | Yes | Not started | Subjects and skills are FE constants | REST under `/api/v1/subjects`, `/api/v1/skills`, `/api/v1/tutors/{id}/capabilities`; also gRPC to Marketplace |
| 04 | social-graph-service | No | Blocked | My Network uses mock data | Service not instantiated |
| 05 | social-content-service | No | Blocked | Posts and media upload are mock (`postApi`, `uploadMedia`) | Service not instantiated |
| 06 | marketplace-service | Yes | Not started | Requests, offers and applications are mock (`createOpportunity`, `opportunityApi`) | FR-06 API under `/api/v1/opportunities` (JWT) |
| 07 | scheduling-service | No | Blocked | No scheduling UI | Service not instantiated |
| 08 | messaging-service | No | Blocked | Messaging pages use mock data | Service not instantiated |
| 09 | review-service | No | Blocked | Ratings are sample data | Service not instantiated |
| 10 | notification-service | No | Blocked | Notifications use mock data | Service not instantiated |
| 11 | subscription-service | No | Blocked | No request quota enforced (SRS BR-12 undefined) | Service not instantiated |
| 12 | search-service | No | Blocked | Find Tutors and Find Requests filter locally | Service not instantiated |
| 13 | feed-service | No | Blocked | Home feed uses mock data | Service not instantiated |

Summary: 1 of 13 integrated, 1 in progress, 2 not started (BE ready), 9 blocked (no BE service). AWS runtime execution and demo seeding remain cloud-authorized work, not local FE acceptance.
