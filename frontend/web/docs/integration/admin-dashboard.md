# Admin Dashboard

Status as of 2026-12-01 · scope: every admin endpoint the API Gateway routes (`infrastructure/kubernetes/ops2/gateway/workload.yaml`), except Review moderation (BE-027).

## Access

- Route `/admin/*` (`app/router`): `AdminGuard` → `AdminLayout` (own header, sidebar, content; learner and tutor layouts unchanged).
- The guard reads `ADMIN` from the Identity access token `roles` claim (`isAdminToken` / `useIsAdmin`). Guests go to sign-in; LEARNER/TUTOR sessions get "Admin access required". It is a UI gate only: every admin endpoint is authorized again by its own service (403 for a tutor token, checked through the edge).
- Identity delegated permissions (`identity.users.read`, `identity.users.status`, `identity.sessions.read`, `identity.sessions.revoke`) are **not** in the token, so a non-ADMIN role with delegated permissions cannot be recognized by the UI; the dashboard opens for ADMIN only.
- `rolesFromToken` (account mode) still ignores ADMIN: an admin's learner/tutor screens are unchanged. A link *Open admin dashboard* appears in My Profile → Account & Security for admins only.
- Admin cache entries live under `['admin', <session user>]` and are dropped on any session change (`bindAdminSession`).

## Screens and APIs

| Screen | APIs | Confirmation |
|---|---|---|
| Users (`/admin/users`) | `GET /api/v1/admin/users?email&page&size` → `{ items, page, size, total }` | — |
| User (`/admin/users/:id`) | `GET /admin/users/{id}`; `POST …/lock\|unlock\|disable\|enable`; `GET /admin/roles`; `PUT/DELETE /admin/users/{id}/roles/{code}`; `GET/DELETE /admin/users/{id}/sessions`; `DELETE …/sessions/{sid}` | Dialog with a required reason (≤ 500, Identity audit log). Actions offered by status: ACTIVE → lock/disable, LOCKED → unlock/disable, DISABLED → enable. Own account allowed with a warning (Identity refuses only the last admin: `LAST_ADMIN`). |
| Roles & permissions (`/admin/roles`) | `GET /admin/roles`, `/admin/permissions`, `/admin/roles/{code}/permissions`; `PUT/DELETE /admin/roles/{code}/permissions/{perm}` | Reason dialog. ADMIN is read-only (Identity: fixed recovery role). |
| Tutor verification (`/admin/tutors`, `/admin/tutors/:id`) | `GET /admin/profiles?status&page&size` → `{ items, page, size, hasNext }`; `GET /admin/profiles/{id}`; `POST /admin/tutors/{id}/verification {status}`; certificate decisions and file links on the same page | Approve/Reject dialog; offered only for PENDING (Profile `decide`). |
| Certificates (`/admin/certificates`) | `GET /admin/certificates?status&page&size`; `POST /admin/certificates/{id}/verification`; file `GET /api/v1/tutors/{uid}/certificates/{id}/file` (signed URL) | Approve/Reject dialog; PENDING only. |
| Subjects / Grades / Skills | `GET ?activeOnly=false`; `POST`; `PATCH /{id}` (subjects PATCH only); skills: `subjectIds`, `GET /skills/{id}/relationships`, `POST /skills/relationships` | Deactivate/activate dialog. Code is fixed after creation (Skill stores it upper-case). The public catalog cache is refreshed after changes. |
| Moderation (`/admin/moderation`) | `GET /api/v1/moderation/posts`, `GET /moderation/posts/{id}/comments` → `{ items, page, size, totalElements }`; `POST /posts\|comments/{id}/moderation/hide\|restore` | Hide/Restore dialog. |

No mock data and no computed statistics: every number shown is a field of an API response (`total`, `totalElements`, like/comment counts).

## Local edge

`scripts/local-edge.mjs` now allows exactly the Gateway admin routes above (ids must be UUIDs, role and permission codes a strict pattern). Still denied: `/internal/**`, `/actuator/**`, `/api/v1/client-logs/**`, any other `/api/v1/admin/**` path (for example Review `/admin/reviews/{id}/visibility`, BE-027). Tests: `tests/local-edge.test.js` (100), `tests/admin-guard.test.jsx` (3).

## Not available (backend)

- User search is by **exact email** only (no partial search, no filter by role or status).
- Profile admin lists return `hasNext` but no total.
- No audit-log read API (reasons are written but cannot be listed).
- Skills: unlinking a subject (`DELETE /skills/subjects/{sid}/skills/{kid}`) is routed but the edit form updates `subjectIds` instead; no relationship delete endpoint.
- Review moderation (`PATCH /admin/reviews/{id}/visibility`): Review blocked by BE-027.
- Becoming a tutor stays BE-012 for self-service; an admin can now grant TUTOR from the user page.

## Smoke (2026-12-01)

`e2e/selenium/smoke/admin-smoke.mjs <admin> <tutor>` PASS: guest → sign-in; tutor → "Admin access required"; admin → dashboard from My Profile, users (596 total, paged); throwaway account found by email, TUTOR granted (new token carries TUTOR), locked (login 401) and unlocked (200); permissions listed; a pending tutor profile approved; certificates listed; subject created and deactivated; a post hidden and restored. API through the edge: tutor token → 403 on `/admin/users`, `/admin/profiles`, `/moderation/posts`.
