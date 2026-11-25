# Identity Service — FE integration

Status as of 2026-11-25 · branch `codex/final-integration` (backend baseline merged
to `dev` at `3a4cb241`; final security correction is pending this branch's merge).

**Acceptance: ACCEPTED for local direct integration (Vite proxy → Identity), with
Gateway route configuration verified in source. AWS HTTPS execution is pending
authorization and real deployment values.**

## Contract references

Read-only sources of truth; the FE adapts to them and never edits them.

| Topic | Source |
|---|---|
| OpenAPI | `services/identity-service/docs/identity/openapi.yaml` |
| Auth flows | `services/identity-service/docs/identity/authentication.md`, `verification.md` |
| Local runtime | `services/identity-service/docs/identity/local-runtime.md` |
| Gateway public routes | `docs/ops/service-route-registry.md`, `gateway/api-gateway/README.md` |

Endpoints used by the FE (`src/entities/session/api/sessionApi.js`):

| Method | Path | Success | FE caller |
|---|---|---|---|
| POST | `/api/v1/auth/register` | 201 | RegisterForm |
| POST | `/api/v1/auth/login` | 200 `{accessToken, refreshToken}` | LoginForm |
| POST | `/api/v1/auth/verification/request` | 202 | CheckEmail (resend) |
| POST | `/api/v1/auth/verification/confirm` | 204 | VerificationResult |
| POST | `/api/v1/auth/token/refresh` | 200 | `shared/api/client.js` (refresh) |
| POST | `/api/v1/auth/logout` | 204 | `sessionApi.logout()` |

Errors are RFC 7807 Problem Details; the FE maps only the `code` field
(`src/shared/api/authErrors.js`) and never parses `detail`.

## Base URL

- One variable: `VITE_API_URL` = Backend Base URL (localhost, public IP or domain,
  optional path prefix). API paths are relative (`/api/v1/...`).
- Normalised and validated in `src/shared/config/apiConfig.js`; an invalid value stops
  `vite` / `vite build` at start-up.
- `npm run dev`: the browser calls same-origin `/api`; the Vite dev server proxies to
  `VITE_API_URL`, so Backend CORS is not needed.
- `npm run build`: the bundle calls `VITE_API_URL` directly (empty = same origin), so the
  Backend must allow the FE origin via CORS ([BE-006]).
- One shared Axios client: `src/shared/api/client.js`. `TUTORNET_API_PROXY_TARGET` is
  obsolete.

## Local setup

1. Identity: follow `local-runtime.md` (`prepare-local.py`, compose, `run-local.sh`) with
   `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result` so email links open
   the FE ([BE-008]). Identity runs on `:8081` and Mailpit on `:58025`.
2. FE: `cp .env.example .env.development.local`, keep `VITE_API_URL=http://localhost:8081`
   then `npm run dev`. No auth-mock flag exists.
3. Real E2E: `npm run test:e2e` (see `e2e/selenium/README.md`).

Secrets stay in `services/identity-service/.local/` and must never be copied into the FE.

## Business rules the FE relies on

- **Password:** NFC-normalised; at least 15 code points and at most 72 UTF-8 bytes; no
  lone surrogates or ISO control characters; not whitespace-only. Mirrored in
  `features/auth-register/model/passwordPolicy.js`; the password is sent unchanged.
- **Login:** accepts an email or a username (no `@`). `AUTHENTICATION_FAILED` also covers
  unverified accounts, so the UI shows one generic message.
- **Register:**
  - A verified email returns 409 `EMAIL_EXISTS`.
  - An unverified email returns 201 and rotates the verification link without replacing
    the stored password (`reclaimUnverified`, [BE-003]).
  - The UI shows generic copy in both cases.
- **Verification:**
  - Link format: `<IDENTITY_VERIFICATION_URL>#token=<43-char base64url>`. The token is
    single-use and is sent only once.
  - Unknown, expired and used tokens all return 400 `INVALID_TOKEN`, shown as one generic
    "invalid" state.
- **Resend:** always 202, which does not reveal whether the account exists. Identity skips a
  new email within 60 s per account; the UI cooldown is 60 s, or `Retry-After` on 429.
- **Rate limits** (per IP per minute): login and confirm 20; register, resend and reset 5.
  429 includes `Retry-After`. Behind the Vite proxy all clients share 127.0.0.1.
- **Session:**
  - Auth endpoints are sent without a bearer token and never trigger refresh.
  - Refresh is single-flight.
  - A session epoch prevents token resurrection after logout.
  - Logout clears local tokens first, then revokes the session on the server.
- **Identity isolation:** a real account gets `INCOMPLETE_PROFILE_USER` (LEARNER, not
  verified) until Profile is integrated. Demo identities apply only to mock sessions, and
  mocks are off by default.

## Test results

| Gate | Result | Evidence |
|---|---|---|
| Lint / build | PASS | `npx eslint .`, `npx vite build` |
| Vitest | PR #80 merge check: 33 files, 2 failures | The two failures were concrete active-filter layout regressions; the fix adds the expected two-row overflow classes and the focused rerun is 26/26. |
| Selenium E2E, 52 cases (email wait 30 s) | 51/52, then **52/52 PASS** | `test-results/selenium-e2e/RUN-20261124-134542`, `RUN-20261124-135004` |
| Selenium E2E, 52 cases, through the local edge (Identity with Kafka) | 50/52, then **52/52 PASS** | `RUN-20261124-152124`, `RUN-20261124-152809` |

The email wait is now 30 s, matching the BE smoke script; it was 15 s, which caused one
VER-002 failure in `RUN-20261124-133511`.

In `RUN-20261124-134542`, FR01-008 failed once: the login request got no response within
the 10 s UI wait. It passed in the other 6 runs (about 2–5 s), and direct login takes about
0.3 s. This looks like a one-off Identity stall, possibly a JVM pause; it is not reproducible.

Coverage by suite: login FR01 (15), registration REG (20), verification and resend VER (11),
session, refresh and logout SES (6). All runs used the real Identity and Mailpit, with no mocks.

## Remaining risks

- AWS Gateway endpoint and live HTTP evidence are unavailable until the SCP/authorization
  blocker is removed.
- Pre-verification account takeover through `reclaimUnverified` is fixed on the final
  integration branch ([BE-003]); the focused regression is 2/2.
- Account enumeration through 201 vs 409 ([BE-004]).
- Tokens are stored in `localStorage`, exposing them to XSS ([BE-005]).
- Direct-mode builds need Backend CORS ([BE-006]).
- Occasional ~30 s Identity login stalls ([BE-017]). These caused FR01-006 in
  `RUN-20261124-152124`.
- SES-002 in the same run failed on a test race: logout returned 204, but the test read
  the status before the response was logged. A fix that waits for the status is pending
  approval.
- Profile is not integrated, so real users see a generic profile placeholder.

[BE-001]: ../BACKEND_ISSUES.md#be-001
[BE-002]: ../BACKEND_ISSUES.md#be-002
[BE-003]: ../BACKEND_ISSUES.md#be-003
[BE-004]: ../BACKEND_ISSUES.md#be-004
[BE-005]: ../BACKEND_ISSUES.md#be-005
[BE-006]: ../BACKEND_ISSUES.md#be-006
[BE-007]: ../BACKEND_ISSUES.md#be-007
[BE-008]: ../BACKEND_ISSUES.md#be-008
[BE-017]: ../BACKEND_ISSUES.md#be-017
