# Identity Service — FE integration

Status as of 2026-11-25 · branch `integration/fe-be-v2` (`origin/dev` `ed598a9` merged on
2026-11-29; Identity and Gateway source identical to `origin/dev` `ed598a9`).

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
| POST | `/api/v1/auth/password/reset/request` | 202 (always) | ForgotPasswordForm |
| POST | `/api/v1/auth/password/reset/confirm` | 204 | ResetPasswordForm |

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
- Approved local verification and reset links (`services/identity-service/.local/runtime.env`):
  `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify-email` and
  `IDENTITY_RESET_URL=http://localhost:5173/reset-password`. `/verify-email` is a FE alias of the
  verification result page.
- With several services running locally, set `VITE_API_URL=http://localhost:8090` (the
  local edge); see [local-environment.md](local-environment.md). Identity-only setups can
  still use `http://localhost:8081`.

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

Coverage by suite: login FR01 (15), registration REG (20), verification and resend VER (12),
session, refresh and logout SES (7). All runs used the real Identity and Mailpit, with no mocks.

**Phase 1B: forgot and reset password (2026-11-25, Identity-only dev proxy `:8081`)**

| Suite | Result | Evidence |
|---|---|---|
| `06-reset` RST-001..017 (16 cases) | **16/16 PASS** | `RUN-20261125-042335` |
| `01-login` FR01 (15) | 15/15 PASS | `RUN-20261125-041955` |
| `02-register` REG (20) | 20/20 PASS | `RUN-20261125-042025` |
| `03-verification` VER (12) | 12/12 PASS (after the approved `/verify-email` expectation) | `RUN-20261125-042616` |
| `04-session` SES (7) | 3/7: SES-003..006 **environment** (see below) | `RUN-20261125-042310` |
| `05-profile` PRO (17) | **NOT VERIFIED** on this run: local edge `:8090` was not running | `RUN-20261125-040717` (PRO-001..017 failed, same cause) |
| Unit: `password-reset.test.jsx` | 43/43 PASS | `npx vitest run` |
| Unit full suite | 776 pass / 2 fail / 10 skip | The 2 failures are the known baseline (`filter-presentation`, `opportunity-regressions`) |
| `npx eslint .`, `npx vite build` | PASS | |

RST-001..017 cover the email gate, identical copy and status for unknown and disabled
accounts, the full flow in a fresh browser (old password refused, new password accepted,
old refresh token 401), used, missing, malformed, wrong and wrong-purpose tokens, client
boundaries (14 characters, 73 bytes, mismatch) with server acceptance of 15 Vietnamese
NFC and NFD characters, double-submit, rate limit with Retry-After (RST-016, last), and
session isolation (RST-017).

**SES-003..006 (environment, not reset):** after login the app calls `GET /api/v1/profiles/me`,
gets 401 (the local Profile is not reachable through the Identity-only proxy, BE-009) and
refreshes. That extra refresh breaks the single-flight counts. The SES suite passed before
the uncommitted Learner Profile work.

**NOT VERIFIED:**
- Token expiry at 15 minutes (not forced, by instruction).
- Google-only account reset (no Google account can be created locally).
- Verify the 60 s cooldown on the server directly (masked by the rate-limit bucket in the run).
- Full PRO regression through the local edge.

- **Forgot / reset password:**
  - Request: 202 for every well-formed email (unknown, verified, unverified, Google-only,
    disabled). The UI shows one copy, and no mail is sent for unknown, Google-only or
    disabled accounts.
  - Link: `<IDENTITY_RESET_URL>#token=<43-char base64url>`, valid 15 minutes, single-use.
    The FE reads the token only from the fragment and removes it from the address bar after
    it is held in memory. It never touches storage or the console.
  - Confirm: 204 on success; the user is sent to Login with a notice and is **not** signed
    in. All refresh tokens are revoked and the access token stops working.
  - Unknown, expired, used and wrong-purpose tokens all return 400 `INVALID_TOKEN`. The UI
    shows one "invalid or expired" state. A verification token is refused for reset.
  - Passwords follow the same policy as register (15 to 72 UTF-8 bytes, NFC, no controls).
    The client checks first; the server stays authoritative.
  - A reset also verifies the LOCAL email (ownership proof), so an unverified account
    becomes verified after a successful reset. This is current Identity behaviour.
  - Cooldown 60 s in the UI and Identity's per-account resend window; Retry-After on 429.

## Remaining risks

- Reset also verifies an unverified account's email (current Identity behaviour; decide if this
  must change).
- `SES-003..006` fail while the Profile call returns 401 on the Identity-only proxy (see Test results).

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

## Account & Security on My Profile (2026-11-30)

INTEGRATED & VERIFIED (local; browser smoke `e2e/selenium/smoke/account-security-smoke.mjs` PASS on a
throwaway account). The existing "Change Password" and "Account settings" buttons (learner and tutor
My Profile) now open real dialogs:

| Feature | Endpoint | Behaviour |
|---|---|---|
| Change password | `POST /api/v1/users/me/password` `{ currentPassword, newPassword }` → 204 | Same password policy as register/reset (`checkNewPassword`); wrong current password → `AUTHENTICATION_FAILED`. Identity bumps the auth version, so **every session ends**: the dialog says so and "Sign in again" logs out locally. Verified: old password 401, new 200. |
| Signed-in sessions | `GET /api/v1/users/me/sessions` | `{ sessionId, createdAt, lastUsedAt, expiresAt, current }`; "This device" first |
| Sign out another session | `DELETE /api/v1/users/me/sessions/{id}` → 204 | Verified: that session's refresh token is then refused (401) |
| Sign out everywhere | `DELETE /api/v1/users/me/sessions` → 204 | Confirmation first; ends this session too, then local logout |

Not integrated yet (UI not designed): change username (`PUT /users/me/username`), change email
(`/users/me/email-change-requests`, `/email-changes/confirm`), Google sign-in/link, disable account.

## Account settings (2026-11-30)

*Account settings* on My Profile (learner and tutor modes) — `features/account-security/ui/AccountSettings.jsx`:

| Feature | API | Notes |
|---|---|---|
| Sign-in methods | `GET /api/v1/users/me/auth-accounts` | Providers `LOCAL` / `GOOGLE` |
| Username | `GET /api/v1/usernames/{u}/availability`, `PUT /api/v1/users/me/username` (`currentPassword`) | Rule `[a-z][a-z0-9_]{2,31}`, reserved names refused. Ends every session; sign-in with the username works. `/users/me` does not return the username, so the current one cannot be shown. |
| Email change | `POST /users/me/email-change-requests` (`email`, `currentPassword`), `…/resend`, `POST /users/me/email-changes/confirm` (`token`) | Confirmation ends every session. The link uses the **verification URL** (BE-028): `/verify-email` first tries verification, and on `INVALID_TOKEN` with a signed-in session tries the email-change confirmation. |
| Sign out other sessions | `DELETE /users/me/sessions/others` | In the sessions panel |
| Disable account | `POST /users/me/disable` (`currentPassword`) | Confirm dialog; signs out. `LAST_ADMIN` (409) shown. |

Not integrated: Google sign-in / link / unlink (`/auth/google`, `/users/me/auth-accounts/google`)
need a Google ID token, and the FE has no Google client ID configured — the *Continue with
Google* button still does nothing (BLOCKED: configuration decision). Admin endpoints have no FE screen.

Smoke (2026-11-30): `e2e/selenium/smoke/account-settings-smoke.mjs` PASS on a throwaway
account (sign-in methods, username → sign in with it, email change via the Mailpit link →
sign in with the new email, disable → login 401). `DELETE /sessions/others` checked by API (204,
current session still 200).
