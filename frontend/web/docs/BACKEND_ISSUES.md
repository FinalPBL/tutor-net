# Backend issues found during FE integration

These findings were reported during FE integration. Status below was reconciled against
the merged Gateway changes in `dev` (`3a4cb241`) and the final integration branch on
2026-11-25.

- **Severity:** High blocks a flow; Medium is a security or integration risk; Low is
  hardening or config.
- **Status:** Open (not fixed) · Proposed (fix suggested to the owner) · Fixed (verified
  on dev) · Won't fix.
- **Owner:** the owning team, not a named person.

| ID | Severity | Summary | Owner | Status |
|---|---|---|---|---|
| [BE-001](#be-001) | High | Gateway has no public routes for `verification/request` and `verification/confirm` | API Gateway | Fixed (verified in `dev`) |
| [BE-002](#be-002) | Medium | Gateway has no route for `logout` | API Gateway | Fixed (verified in `dev`) |
| [BE-003](#be-003) | Medium | `reclaimUnverified` replaces the password of an unverified account | Identity Service | Fixed (final integration branch) |
| [BE-004](#be-004) | Low | Register reveals account state (201 vs 409) | Identity Service | Open |
| [BE-005](#be-005) | Medium | Bearer tokens must live in `localStorage`; no HttpOnly cookie option | Identity Service (FE follows) | Open |
| [BE-006](#be-006) | Low | Local Identity CORS is off, so a direct-mode FE build cannot call it | Identity Service | Open |
| [BE-007](#be-007) | Medium | No local runtime for the API Gateway | API Gateway | Open |
| [BE-008](#be-008) | Low | Verification link target is not set for the FE in local config | Identity Service | Open (workaround) |
| [BE-017](#be-017) | Low | Intermittent ~30 s Identity login latency | Identity Service | Open (monitoring) |

<a id="be-001"></a>
## BE-001 — Gateway: verification routes are public

- **Evidence:** `dev` contains the public POST routes for both verification request and
  confirmation aliases, with no token relay and the Gateway's configured rate limits.
- **Verification:** Gateway route configuration and Maven verification passed before the
  PR #79 merge; hosted workflow results were unavailable because of exhausted credits.

<a id="be-002"></a>
## BE-002 — Gateway: logout route is public

- **Evidence:** `dev` exposes `POST /api/v1/auth/logout` through the Gateway as an
  anonymous route. Identity still receives the refresh token in the request body and
  revokes the server-side family.
- **Verification:** Gateway route configuration and Maven verification passed before the
  PR #79 merge; hosted workflow results were unavailable because of exhausted credits.

<a id="be-003"></a>
## BE-003 — Identity: pre-verification account takeover (fixed)

- **Evidence:** the vulnerable implementation was confirmed in the source. The fix keeps
  the existing password, rotates only the verification action, and requires the mailbox
  owner to use the normal password-reset flow after verification if a new password is
  needed.
- **Verification:** the original reclaim flow and a new claimant-after-owner regression
  test pass in `AuthenticationFlowIT` (2/2 focused tests).

<a id="be-004"></a>
## BE-004 — Identity: registration enumeration

- **Evidence:**
  - E2E REG-020: a verified email returns 409 `EMAIL_EXISTS`.
  - E2E REG-015: an unverified email returns 201.
  - The reclaim response returns the existing ids.
- **Impact:** the HTTP status reveals whether an email is registered. The FE shows the
  same copy in both cases, but the status remains visible.
- **Proposal:** return the same 201/202 response for every case and notify the address
  owner by email.

<a id="be-005"></a>
## BE-005 — Token storage

- **Evidence:** the contract returns `accessToken` and `refreshToken` in the JSON body;
  there is no cookie mode. The FE stores both in `localStorage` (`shared/api/client.js`).
- **Impact:** any XSS can steal the refresh token.
- **Proposal:** issue the refresh token as an HttpOnly, Secure, SameSite cookie for
  `/token/refresh` and `/logout`; the FE would then keep the access token in memory only.
  This needs CSRF and Gateway design.

<a id="be-006"></a>
## BE-006 — Identity: CORS off in the local runtime

- **Evidence:**
  - `CORS_ENABLED` defaults to `false` (`application.yml`).
  - A preflight `OPTIONS /api/v1/auth/login` from another origin returns 401 with no
    `Access-Control-Allow-Origin` header.
- **Impact:** only `npm run dev` with the proxy works locally. A built bundle that calls
  `VITE_API_URL` directly is blocked.
- **Proposal:** configuration only, no code change. Set `CORS_ENABLED=true` and
  `CORS_ALLOWED_ORIGINS=<FE origin>` per environment. At the edge, use Gateway
  `gateway.origins`.

<a id="be-007"></a>
## BE-007 — Gateway: no local runtime

- **Evidence:** `gateway/api-gateway/README.md`:
  - The Gateway starts with no routes.
  - It needs HTTPS JWKS and TLS Redis.
  - The `local-test` profile is for tests only.
- **Impact:** the FE cannot be verified through the Gateway locally. Gateway-specific
  behaviour (30 s JWT skew, quota, header stripping) is untested end-to-end.
- **Proposal:** a documented local Gateway profile or compose setup with the Identity
  routes.

<a id="be-008"></a>
## BE-008 — Identity: FE verification URL in local config

- **Evidence:** `local-runtime.md` says the email link points to a "frontend not yet
  provided", and `run-local.sh` does not set the FE URL.
- **Impact:** email links do not open the FE unless the developer overrides the variable.
- **Workaround:** start Identity with
  `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result`.
- **Proposal:** make this the documented local default.

<a id="be-017"></a>
## BE-017 — Intermittent ~30 s login latency

- **Evidence:**
  - The local edge log on 2026-11-24 has two concurrent `POST /auth/login` requests that
    took 30 665 ms and 30 667 ms; every other login took 0.3–0.6 s.
  - A similar stall (no response within 10 s) happened earlier, before the edge or Kafka
    was introduced (E2E FR01-008, `RUN-20261124-134542`).
  - The Identity log shows no errors, and its scheduled jobs did not stall.
- **Suspected cause:** `login` holds `store.lockByEmail(...)` across password hashing.
  Under host load (8 GB RAM, load ≈ 8.8), concurrent logins for the same account queue
  behind each other. Not confirmed.
- **Impact:** an occasional E2E failure (FR01-006 or FR01-008). Behind the Gateway, whose
  response deadline is 5 s, the same stall would surface as a 504.
- **Proposal:** the owner profiles login latency under concurrency and checks the scope
  of the lock.
