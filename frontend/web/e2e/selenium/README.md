# Selenium E2E — real Identity and Profile Services (no mocks)

Browser tests for login, registration, email verification and session handling against
the **real** Identity Service through the Vite dev proxy, with verification emails read
from **Mailpit**, and Learner Profile tests (`05-profile`, `PRO-*`) against the **real**
Profile Service (Kafka provisioning, S3-compatible avatar storage). Reuses the structure of the earlier mock-era suite (node:test runner,
fresh Chrome profile per test, per-test evidence, custom reporter); the mock assertions,
Excel data and API blocking were replaced by real-contract checks.

## Prerequisites

| Component | Requirement |
|---|---|
| Identity Service | running, `IDENTITY_AUTH_ENABLED=true`, `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result` |
| Mailpit | HTTP API on `http://localhost:58025` (SMTP target of Identity) |
| Vite dev server | `VITE_API_URL=<Identity :8081 or local edge :8090> npx vite --port 5173 --strictPort` (dev proxy → Backend Base URL) |
| Profile Service (05-profile only) | reachable behind the same `VITE_API_URL` (local edge `:8090`), with Kafka provisioning and S3 storage — see [local-environment.md](../../docs/integration/local-environment.md) |
| Marketplace + Skill (07-marketplace only) | Marketplace `:8084` (JWT, `SKILL_GRPC_ENABLED=true`) and Skill `:8085` (gRPC mTLS listener, ADMIN API reachable on `http://localhost:8085` for MKT-003/MKT-010) behind the same local edge; Skill catalog contains `MATH`, `PHYSICS`, `CHEMISTRY` and `GRADE_9`–`GRADE_11`. Set `E2E_MKT_ADMIN_EMAIL` (verified ADMIN) and `E2E_MKT_TUTOR_EMAIL` (verified TUTOR-only account, granted by that ADMIN, BE-012); both use the suite password |
| Chrome | installed; Selenium Manager resolves the matching chromedriver (or set `CHROMEDRIVER_PATH`) |

## Run

```bash
npm run test:e2e                 # headless, all suites
npm run test:e2e -- --headed     # visible Chrome
npm run test:e2e -- --only=03    # one file (01-login, 02-register, 03-verification, 04-session, 05-profile, 06-reset, 07-marketplace)
```

Overrides: `E2E_BASE_URL`, `E2E_MAILPIT_URL` (local hosts only), `HEADLESS`, `CHROMEDRIVER_PATH`.

A preflight aborts the run (exit 2, no tests executed) unless the frontend answers, the
proxy reaches Identity (`400 VALIDATION_ERROR` probe), Mailpit answers and the served app
contains no mock authentication (no auth-mock module, no Check Email demo panel). When
`05-profile` is selected it also requires `GET /api/v1/profiles/me` without a token to
answer `401` (the proxy reaches Profile). When `07-marketplace` is selected, `GET /api/v1/opportunities` and
`GET /api/v1/subjects` without a token must answer `401` (the edge reaches Marketplace and Skill).

### One-off smoke scripts (not part of the regression run)

`e2e/selenium/smoke/*.mjs` are short browser checks used while integrating a feature, each run
as `node e2e/selenium/smoke/<name>.mjs <email>` against the local stack: `social-smoke`,
`notification-smoke` (blocked by BE-027), `account-security-smoke`, `account-settings-smoke`
(destructive: use a throwaway account), `tutor-profile-smoke` and `tutor-verification-smoke`
(TUTOR account; the latter needs an admin to reject the profile first), and
`admin-smoke <admin email> <tutor email>` (creates a throwaway account, a fixture subject, and
hides/restores one post), and `auth-role-ux-smoke <LEARNER+TUTOR email> [TUTOR-only email]` (FIX-12: creates a
throwaway learner; checks Learner mode by default, the remembered mode, the honest Become a Tutor
page and the session-ended notice; leaves the tutor account in Learner mode). `wave0-smoke <LEARNER+TUTOR email> <email with an avatar>`
(read-only: FIX-13 role filtering, no sample data on Messaging/Notifications/My Network/Home/Find
Tutors, legacy routes, two-tab refresh, avatar after refresh and sign-in; tries Safari).

## Results / evidence

`test-results/selenium-e2e/RUN-<timestamp>/`:

- `SUMMARY.md` — table: ID, test case, expected, status, time, actual/error
- `results.json` — machine-readable results (statuses only from node:test events)
- `environment.json` — preflight, git HEAD/branch, Node version
- `evidence/<ID>.json` — expected, actual, observed `/api` traffic (method/path/status), final URL
- `screenshots/<ID>.png` — on failure only

Evidence is redacted before writing: JWTs, 43-char action/refresh tokens and password
values never reach disk. Failures are never retried away.

## Rate limits

Identity limits per client IP per minute: login/confirm 20, register/resend 5. Through
the proxy everything is 127.0.0.1, so `helpers/pacer.js` keeps the suite at
register/resend 4, login/confirm 15 per minute and waits for the next window when needed.
`VER-010` exhausts the resend window on purpose (429 behaviour). Identity also suppresses
a resend within 60 s of the previous email per account (`VER-011`).

## Data

Each run creates throwaway accounts `e2e-<runId>-<tag>@example.test` in the local
Identity database (and, for `05-profile`, their provisioned profiles, educations and a 2×2
PNG avatar in local storage; PRO-011 removes one again). Nothing is cleaned up automatically.
