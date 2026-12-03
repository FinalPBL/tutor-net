# Backend issues found during FE integration

Each issue was reported by the FE, which does not change Backend code. Status was
checked against `origin/dev` `586bdae` on 2026-11-24 (BE-009 to BE-014 added the same day;
BE-018 to BE-020 added on 2026-11-25 during the Learner Profile integration). The Gateway
and Identity statuses were then reconciled against the merged Gateway changes in `dev`
(`3a4cb241`) and the final integration branch on 2026-11-25.

- **Severity:** High blocks a flow; Medium is a security or integration risk; Low is
  hardening or config.
- **Status:** Open (not fixed) · **Blocked** (an FE flow cannot be built until the owner adds
  the missing API; the FE shows no workaround) · Proposed (fix suggested to the owner) · **Fixed on feature
  branch** (a commit on a remote `feat/*`/`fix/*` branch fixes it; not merged into `dev`, not
  run locally — the issue stays open) · **Merged** (in `dev`, not yet run locally) · **Fixed —
  runtime verified** (in `dev` and verified on the local stack) · **RESOLVED_LOCAL** (the fix commit
  on a feature branch was built and verified on the local stack; not merged into `dev` yet) · Won't fix. Status changes only
  after the code is read; the local stack still runs the builds named in
  [local-environment.md](integration/local-environment.md).
- **Owner:** the owning team, not a named person.

| ID | Severity | Summary | Owner | Status |
|---|---|---|---|---|
| [BE-001](#be-001) | High | Gateway has no public routes for `verification/request` and `verification/confirm` | API Gateway | Fixed (verified in `dev`) |
| [BE-002](#be-002) | Medium | Gateway has no route for `logout` | API Gateway | Fixed (verified in `dev`) |
| [BE-003](#be-003) | Medium | `reclaimUnverified` replaces the password of an unverified account | Identity Service | Fixed (final integration branch) |
| [BE-004](#be-004) | Low | Register reveals account state (201 vs 409) | Identity Service | Open (re-checked 2026-12-03) |
| [BE-005](#be-005) | Medium | Bearer tokens must live in `localStorage`; no HttpOnly cookie option | Identity Service (FE follows) | Open |
| [BE-006](#be-006) | Low | Local Identity CORS is off, so a direct-mode FE build cannot call it | Identity Service | Open |
| [BE-007](#be-007) | Medium | No local runtime for the API Gateway | API Gateway | Open |
| [BE-008](#be-008) | Low | Verification link target is not set for the FE in local config | Identity Service | Open (local workaround applied 2026-11-25: verify and reset links use 5173) |
| [BE-009](#be-009) | High | No local runbook that runs real Identity + Kafka + Profile together | Identity + Profile | Open (env-only workaround verified) |
| [BE-010](#be-010) | Medium | No provisioning backfill: older accounts never get a profile | Identity + Profile | Open |
| [BE-011](#be-011) | Medium | Path collisions between services behind one Base URL | API Gateway (route registry) | Open |
| [BE-012](#be-012) | High | No self-service path to the TUTOR role | Identity + Profile | **Integrated locally, PRs not merged** (2026-12-04: Web on #111 `dbc04b23` + #105 `e3182c84`, E2E PASS; closes when both merge) |
| [BE-051](#be-051) | Low | BACKEND_CONTRACT_GAP: a rejected tutor application has no reason for the applicant | Profile | Open |
| [BE-013](#be-013) | Medium | Profile contract lacks fields the UI collects | Profile Service (+ Skill) | Open |
| [BE-014](#be-014) | Low | Profile and A04 runbooks are PowerShell-only | Profile Service / QA | Open |
| [BE-015](#be-015) | Medium | The Profile compose image `minio/minio` can no longer be pulled | Profile Service | Open (workaround) |
| [BE-016](#be-016) | Low | The local location seed has only one fixture location | Profile Service | Open |
| [BE-017](#be-017) | Low | Intermittent ~30 s Identity login latency | Identity Service | Open (monitoring) |
| [BE-018](#be-018) | Medium | Avatar links are signed URLs on the storage host, behind an extra authenticated call | Profile Service | Open (FE handles it) |
| [BE-019](#be-019) | Medium | Gateway does not route `GET /api/v1/users/me` or any Profile path | API Gateway | Configuration resolved — Runtime verification pending |
| [BE-020](#be-020) | Medium | BACKEND_CONTRACT_GAP: implausible names, education values and years are accepted; two completion states without a shared meaning | Profile Service | Open |
| [BE-021](#be-021) | High | Profile Service at `dev` HEAD does not start: `ObjectStorage` has two constructors and no `@Autowired` | Profile Service | Open (re-checked 2026-11-30; local runs use `332b60d^`) |
| [BE-022](#be-022) | Medium | Identity `run-local.sh` uses profile `local-docs`, which the Kafka SASL startup check now rejects | Identity Service | Open (env-only workaround, re-checked 2026-11-30) |
| [BE-023](#be-023) | High | Marketplace publishes no opportunity created/updated event; Feed and Search never receive opportunities | Marketplace (+ Feed, Search) | Fixed on feature branch (`feat/marketplace-service` `f18fd46`, 2026-12-03) |
| [BE-024](#be-024) | Medium | BACKEND_CONTRACT_GAP: Marketplace list has no filters or page metadata; UI fields missing from the contract | Marketplace | Partly fixed on feature branch (`f9a66db`): subject/grade filters, `X-Total-Count`/`X-Has-Next`, relationship `opportunityId`, length limits; rest open |
| [BE-025](#be-025) | Medium | Skill validation is a no-op outside production; FE subject/grade ids are not Skill UUIDs | Marketplace + Skill | Open; catalog seed fixed on feature branch (`feat/skill-service` `bccbebb`) |
| [BE-026](#be-026) | Low | No local runbook or compose dependencies for Marketplace | Marketplace | Open |
| [BE-027](#be-027) | High | Notification, Review, Messaging and Search reject every Identity access token (`typ: at+jwt`) with 401 | Notification, Review, Messaging, Search | Messaging (`335a39a`) and Notification (`c21f13d`): fixed on feature branch, not merged. Review, Search: open (re-checked 2026-12-03); **PR #93 (`54e49a9`): Notification and Messaging accept Identity tokens — runtime verified locally 2026-12-03** (Review, Search still open) |
| [BE-028](#be-028) | Low | BACKEND_CONTRACT_GAP: the email-change link uses the email verification URL | Identity Service | Open (FE handles it) |
| [BE-029](#be-029) | Medium | Access tokens stay usable for up to 10 minutes after logout, role revocation or account lock in services that do not check the session | Identity + resource services | Open (decision needed) |
| [BE-030](#be-030) | Medium | Granting a role revokes every session: the user is signed out instead of receiving the new role | Identity Service | Open (decision needed; FE explains the sign-out) |
| [BE-031](#be-031) | Medium | Review and Search build their JWT decoder from the issuer only and do not check the audience | Review, Search | Open (re-checked 2026-12-03 on `feat/review-reputation-service` and `dev`) |
| [BE-032](#be-032) | Medium | Marketplace called Skill gRPC inside the transaction (and after the row lock on update) | Marketplace | Fixed on feature branch (`feat/marketplace-service` `2656c93`) |
| [BE-033](#be-033) | Medium | Messaging needs Firebase (custom token + Firestore listener) that no environment provides yet | Messaging / Infra | Open (configuration): project `tutornet-dev` provided 2026-12-03; rules not deployed, Messaging not connected. FE chat ready, waiting |
| [BE-034](#be-034) | High | BACKEND_CONTRACT_GAP: matched learner and tutor cannot see each other's profile until it is published | Profile Service | **Blocked** (all Profile APIs re-checked 2026-12-03) |
| [BE-035](#be-035) | Medium | BACKEND_CONTRACT_GAP: no API reads the viewer's follow state (following, followers, connections, "do I follow X") | Social Graph | **Blocked** |
| [BE-036](#be-036) | Medium | Feed sends Marketplace events to the DLT and the cause is not logged (logback `requestId` defect) | Feed (+ platform logging) | Open |
| [BE-038](#be-038) | High | Marketplace (`feat/marketplace-service` `f9a66db`) answered 422 on reads of an OFFLINE request stored without a province | Marketplace | **RESOLVED_LOCAL** — `dbfd8ee`, built and verified locally 2026-12-03; not merged into `dev` |
| [BE-039](#be-039) | Medium | BACKEND_CONTRACT_GAP: chat read receipts / unread counts need a client Firestore write (`reads/{uid}`) | Messaging | **Worked around in FE** (FIX-26 writes own `reads/{uid}` as the rules allow) |
| [BE-046](#be-046) | Medium | BACKEND_CONTRACT_GAP (P1): no presence (online/offline, devices) | Messaging / Firebase | Open |
| [BE-047](#be-047) | Medium | BACKEND_CONTRACT_GAP (P2): no push (device tokens, FCM) | Notification | Open |
| [BE-048](#be-048) | Medium | BACKEND_CONTRACT_GAP (P3): `NEW_MESSAGE` stays unread after the chat is read | Notification / Messaging | Open |
| [BE-049](#be-049) | Medium | BACKEND_CONTRACT_GAP (P4): no conversation summary (last message, unread per member) | Messaging | Open (FE uses 2 listeners per conversation) |
| [BE-050](#be-050) | Low | BACKEND_CONTRACT_GAP: read state is the write's server time, not "read up to message X" | Messaging / Firebase rules | Open (FE writes only online) |
| [BE-037](#be-037) | High | PR #93 is not deployable as is: Gateway routes not committed, Feed `V3` migration below applied `V300`, Feed→Profile token minted from the Identity private key | Social team / Gateway / Identity | Open |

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
- **Re-check (2026-12-03, Auth & Role audit, local HEAD build):** registering an unverified
  email again → `201`; registering a verified email again → `409`. Login before verification and
  login with a wrong password both answer `401 AUTHENTICATION_FAILED` (no difference there).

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

- **2026-11-25:** the local runtime now uses `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify-email`
  and `IDENTITY_RESET_URL=http://localhost:5173/reset-password` (approved). The FE serves
  `/verify-email` as an alias of the verification result page; the workaround above (`/verify/result`)
  is no longer what runs locally.

- **Evidence:** `local-runtime.md` says the email link points to a "frontend not yet
  provided", and `run-local.sh` does not set the FE URL.
- **Impact:** email links do not open the FE unless the developer overrides the variable.
- **Workaround:** start Identity with
  `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result`.
- **Proposal:** make this the documented local default.

<a id="be-009"></a>
## BE-009 — No combined local runtime for Identity + Kafka + Profile

- **Evidence:**
  - Identity local (`.local/runtime.env`) leaves `KAFKA_ENABLED`, `OUTBOX_ENABLED` and
    `IDENTITY_PROVISIONING_ENABLED` at their default `false`, so `identity.user.created`
    is never published.
  - Profile `application-local.yml` trusts the WireMock Identity (`:58083`) as issuer,
    JWKS and access-context.
  - A04 (`integration-tests/identity-profile-e2e`) wires the real services but needs
    PowerShell and tears everything down after its tests.
- **Impact:** with a real Identity login, local Profile returns 401 (wrong issuer) or 409
  `PROFILE_NOT_READY` (no provisioning event). Learner Profile cannot be accepted locally.
- **Proposal:** runtime overrides only, no source change, the same as A04:
  - Identity: `KAFKA_BOOTSTRAP_SERVERS=localhost:59094`, `KAFKA_ENABLED=true`,
    `OUTBOX_ENABLED=true`, `IDENTITY_PROVISIONING_ENABLED=true`.
  - Profile: `IDENTITY_BASE_URL`, `IDENTITY_ISSUER`, `IDENTITY_JWKS_URI` and
    `PLATFORM_SECURITY_JWT_ISSUER_URI` point to `http://localhost:8081`;
    `IDENTITY_CLIENT_SECRET` comes from the Identity local consumer secret.
  - Optional: a bash runner, pending owner approval.
- **Verified on 2026-11-24:** a new account was provisioned through Kafka and
  `GET /profiles/me` returned 200 `PENDING`
  (see `docs/integration/local-environment.md`).

<a id="be-010"></a>
## BE-010 — No provisioning backfill

- **Evidence:** `identity.user.created` is written to the outbox only when an account is
  registered with provisioning enabled. Profile creates rows only from that event.
- **Impact:** accounts registered while provisioning was off (every account in the
  current local DB) stay `PROFILE_NOT_READY` permanently. Acceptance must use newly
  registered accounts.
- **Proposal:** an owner-run replay or backfill job for existing users.

<a id="be-011"></a>
## BE-011 — Path collisions behind a single Base URL

- **Evidence:**
  - Profile owns `GET /api/v1/tutors/{userId}`, while Skill owns
    `/api/v1/tutors/{id}/capabilities`, `/teaching-pairs` and `/skills`.
  - `POST /api/v1/client-logs/batch` is implemented by Profile, Skill and Marketplace.
- **Impact:** any edge (Gateway or local reverse proxy) needs exact path rules. A plain
  prefix rule routes Skill calls to Profile.
- **Proposal:** record ownership of these paths in `docs/ops/service-route-registry.md`,
  or move them under service-unique prefixes.

<a id="be-012"></a>
## BE-012 — No self-service path to the TUTOR role

- **Evidence:** registration grants only `LEARNER` (`JdbcIdentityStore`). The TUTOR
  role is granted only through the admin API `/api/v1/admin/users/{id}/roles`.
- **Impact:** Profile tutor endpoints require TUTOR (403 otherwise). The FE flow "Become
  a Tutor" (DRAFT → SUBMITTED → APPROVED/REJECTED) has no Backend.
- **Proposal:** a tutor application API (draft, submit, review, rejection reason) that
  grants TUTOR on approval.
- **Re-check (2026-11-30, `origin/dev`):** still open. Identity has no role request or tutor
  application endpoint (`AccountController` only has account, password and sessions; roles
  change only through the admin API). Exactly what stays blocked: the "Become a Tutor"
  application (draft/submit/review) and any learner → tutor upgrade. Not blocked: every
  Profile tutor endpoint and Skill teaching pairs for an account that already has TUTOR —
  these are now integrated (see `integration/profile-service.md`).
- **Re-check (2026-12-03, Auth & Role audit):** still open. Identity exposes no tutor application or
  role request endpoint; TUTOR is granted only by `PUT /api/v1/admin/users/{id}/roles/TUTOR`
  (ADMIN only — a learner calling it gets `403`). Granting a role also revokes every session of
  that user (BE-030). The FE removed its simulated application in FIX-12: Become a Tutor now says
  that registration is not available yet and submits nothing. API proposal with two activation
  options for the team to choose from:
  [identity-service.md — Proposal: Become a Tutor API](integration/identity-service.md#proposal-become-a-tutor-api-be-012).
- **Integrated locally (2026-12-04, not merged):** Identity PR #111 (`task/identity-become-tutor`
  `dbc04b23`) consumes `profile.tutor.verification.decided` (group `identity-tutor-verification-v1`,
  inbox) and grants / revokes TUTOR; Profile from PR #105 (`integration/identity-become-tutor-e2e`
  `e3182c84`) lets a Learner keep a private Tutor DRAFT (`PATCH /profiles/me` `tutor`), upload
  certificates, submit `POST /profiles/me/tutor/verification-requests`, and publishes the admin
  decision through its outbox (migration `V301__tutor_application_submission`: one additive column).
  The event contract matches on both sides (topic `profile.events.v1`, key `userId`, payload
  `userId, status, decidedBy, decidedAt`). The Web (branch `integration/fe-social-pr93`) took the
  logic selectively: Become a Tutor form (draft, certificates, submit, resubmit), status while under
  review (read every 3 s while PENDING, visible tab only), and on approval a token refresh every 3 s
  (no sign-out) until the token carries TUTOR. The mode is never switched automatically: the user
  chooses Switch to Tutor mode (on the page or in the Me menu).
- **E2E (real stack of #105: Identity #111, Profile + Gateway #105, Kafka, Postgres, MinIO-compatible
  silo, Mailpit; Chrome):** register + verify → draft → certificate → submit → Admin UI Reject →
  learner sees it without reload → resubmit → Admin UI Approve → Kafka → Identity grants TUTOR in
  <0.1 s → the page refreshes the session and opens `/me` in Tutor mode (token roles
  `LEARNER, TUTOR`, refresh token rotated, never signed out). Profile outbox: 2 decisions PUBLISHED;
  Identity inbox: 2 processed. PASS.
- **Unified local runtime (2026-12-04):** Identity #111 and a Profile build of PR #93 + #105
  (combined locally with `git merge-tree`, backend part conflict-free; no commit, no branch) on the
  existing local databases (Identity V300 inbox and Profile V301 applied after a dump of both).
  Smoke: register → Profile provisioned from Kafka → draft → submit → approve → TUTOR in the session
  2.6 s after the decision (was about 11.8 s with 15 s polling); the page stays in Learner mode until
  Switch to Tutor mode. **Merge note:** the Profile of #105 does not contain PR #93's
  `ProfileDirectoryController` / internal projection; whichever merges second must keep both.
- **Notes for merge:** `V301` sorts after `V3`, so a later `V4…V300` on `dev` would be out of order for
  databases that already applied `V301` (Flyway validation). Local Mac: Mailpit SMTP through Docker
  Desktop port forwarding did not answer; a socat relay on the compose network was used (no source
  change). `minio/minio` is not pullable; the base compose's pinned `pgsty/silo` image was used.

<a id="be-013"></a>
## BE-013 — Profile contract lacks fields used by the UI

- **Evidence:** Profile OpenAPI `ProfilePatch` and `Mine` against the FE forms.
- **Gaps:**
  - Learner: no `phone`, `learningGoal` or `interestedSubjects`.
  - Tutor: no `headline`, `achievements` or `availability`; subjects belong to Skill.
  - Teaching mode values differ: the FE uses `HYBRID`, the API uses `BOTH`. The FE will
    map between them.
- **Proposal:** owner decides whether to add the fields or have the FE drop them.
- **FE handling (2026-11-25):** Learner `phone`, `interestedSubjects` and `learningGoal`
  are shown disabled ("Not supported yet") and are never stored, locally or remotely.
  `currentGrade` is free text (≤ 50); the FE stores the readable grade name. Verified
  live: `PATCH /profiles/me` with `phone` returns `422 VALIDATION_FAILED` ("Unknown or
  read-only field").

<a id="be-014"></a>
## BE-014 — PowerShell-only runbooks

- **Evidence:** Profile `scripts/*.ps1` and A04 `run.ps1`; macOS has no `pwsh` by
  default.
- **Proposal:** bash equivalents for seeding locations and the combined runtime.
  `publish-fixtures` is intentionally excluded because it publishes fake users.

<a id="be-015"></a>
## BE-015 — Profile compose: MinIO image unavailable

- **Evidence:** `docker compose up minio` fails with `pull access denied for minio/minio`
  (`compose.yaml` pins `minio/minio:RELEASE.2025-09-07T16-13-09Z`). A04 already
  replaced it with `pgsty/silo` (digest-pinned, S3-compatible).
- **Impact:** Profile local storage (avatar, certificates) cannot start as documented.
- **Workaround:** run A04's S3-compatible image on the same loopback ports and with the
  same local credentials. The compose file is not changed.
- **Proposal:** the owner updates the Profile compose to A04's pinned image.

<a id="be-016"></a>
## BE-016 — Local location data is a single fixture

- **Evidence:** `scripts/seed-locations.sql` inserts one location (`Fixture City`). The
  Profile README says the production location source is out of local scope.
- **Impact:** the location picker can show only one option locally, and the FE list of
  5 districts has no Backend match.
- **Proposal:** a realistic local seed, or the production source of locations.
- **FE handling (2026-11-25):** the learner and personal location pickers now load
  `GET /api/v1/locations`; the static FE district list was removed. Locally the only
  option is `Fixture District, Fixture City`.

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

<a id="be-018"></a>
## BE-018 — Avatar links: signed storage URLs behind an extra call

- **Evidence (2026-11-25, live):**
  - `PUT /api/v1/profiles/me/avatar` → `200 {"avatarUrl":"/api/v1/profiles/<userId>/avatar"}`.
  - `GET` that path with the bearer token → `200 {"url":"http://localhost:59100/profile-template/…?X-Amz-…&X-Amz-Expires=300…","expiresAt":…}`;
    without a token → `404`.
  - The signed URL points at the storage endpoint itself (`localhost:59100`).
- **Impact:**
  - The browser loads the image directly from the storage host, so that host must be
    reachable by end users in every environment (not only the API Gateway).
  - Every avatar render needs one authenticated round trip, and links expire after 5 min.
    The FE refreshes them every 4 min and never caches them across sessions.
  - Public avatars (`GET /learners/{id}`) cannot be shown to signed-out visitors.
- **Proposal:** the owner confirms the production storage/CDN host for signed URLs and
  whether `avatarUrl` should be a directly usable URL (or a redirect) for public profiles.
- **FE handling:** no storage host is configured in the FE. Links are refreshed from
  `expiresAt`; a link that fails to load is re-fetched once, then initials are shown
  (Selenium PRO-012). Two links signed within the same second are identical.

<a id="be-019"></a>
## BE-019 — Gateway: no route for the current account or Profile

- **Evidence:** `gateway/api-gateway` `GatewaySettings` registers only
  `/api/v1/auth/register`, `/login` and `/token/refresh` publicly (see BE-001, BE-002).
  `GET /api/v1/users/me` (Identity API-11, returns `{ userId, email, roles }`) and
  `/api/v1/profiles/**`, `/api/v1/locations` are not routed.
- **Impact:** through the Gateway, My Profile cannot load the account email or any
  Profile data. Locally the FE uses the loopback edge, which routes these paths.
- **Proposal:** register `GET /api/v1/users/me` (authenticated) and the Learner Profile
  paths used by the FE: `/api/v1/profiles/me`, `/me/avatar`, `/me/educations/**`,
  `/api/v1/profiles/{userId}/avatar`, `/api/v1/locations`.
- **Status (2026-11-29): Configuration resolved — Runtime verification pending.** After
  merging `origin/dev` `ed598a9`, the Gateway route configuration
  `infrastructure/kubernetes/ops2/gateway/workload.yaml` (commit `332b60d`) lists every path
  the FE uses, each with `relay-token: true`:
  - `identity-users-me` `GET /api/v1/users/me` (line 34)
  - `profile-me` `GET, PATCH /api/v1/profiles/me` (line 61)
  - `profile-educations` `GET, POST /api/v1/profiles/me/educations` (line 62)
  - `profile-education` `GET, PATCH, DELETE /api/v1/profiles/me/educations/{id}` (line 63)
  - `profile-avatar` `PUT, DELETE /api/v1/profiles/me/avatar` (line 69)
  - `profile-public-avatar` `GET /api/v1/profiles/{userId}/avatar` (line 70)
  - `profile-locations` `GET /api/v1/locations` (line 77)

  This is source configuration only. No request has been sent through a running Gateway
  for these paths, and the same manifest keeps a Phase 2 interlock (no Pods before digest,
  routes, credentials and egress review, line 172). The FE still runs locally through the
  loopback edge. Close this issue only after the Learner Profile flow passes through the
  deployed Gateway (Selenium PRO-* with `VITE_API_URL` set to the Gateway).

<a id="be-020"></a>
## BE-020 — BACKEND_CONTRACT_GAP: profile data plausibility and completion semantics

### 1. Business validation

- **Evidence (2026-11-25):**
  - Manual test (UI): an education with `institutionName="m"`, `degree="1"`,
    `fieldOfStudy="1"`, `startYear=1`, `endYear=11` was saved.
  - Reproduced live through the local edge: `POST /profiles/me/educations` with that body →
    `201`, stored unchanged. Also `201` for `startYear 1 → endYear 5` and `9999 → 9999`.
  - `bio` and `description`: 20 000 characters → `200` / `201`.
  - The validators are: text is non-blank after trimming and ≤ max code points
    (`MergePatch.text`; `fullName` 150, `institutionName` 255, `degree` 150,
    `fieldOfStudy` 255, `bio`/`description` unbounded); years are integers 1..9999 with
    start ≤ end (`Fields.year`, `Values.YearRange`). There is no minimum length, no
    letter/character rule, no plausible year range and no maximum duration.
- **FE handling:** the FE mirrors exactly these rules (it may not invent business rules), so
  the values above are valid for the FE too.
- **Proposal (owner decides; the FE mirrors whatever is adopted, with the same messages):**

  | Field | Proposed rule |
  |---|---|
  | All text | Unicode NFC, trim, collapse internal whitespace, reject control characters. |
  | Full name | 2–150 code points; at least one letter (`\p{L}`); letters, combining marks, spaces, `'`, `-`, `.` only (Vietnamese diacritics allowed). |
  | Institution | 2–255; at least one letter; not digits/punctuation only. |
  | Degree | optional; 2–150 with at least one letter — or an enumeration (for example High school, Associate, Bachelor, Master, Doctorate, Other) with free text only for Other. |
  | Field of study | optional; 2–255; at least one letter. |
  | Start year | optional; 1900 ≤ start ≤ current year + 1 (enrolment confirmed for next year). |
  | End year | optional; start ≤ end ≤ current year + 10 (expected graduation); with both set, end − start ≤ 15. |
  | Bio / description | maximum length (for example 500 / 2 000). |

  "Current year" should come from the server clock in a fixed time zone
  (`Asia/Ho_Chi_Minh`) so the FE and Backend agree at year boundaries.

### 2. Completion states

- **Evidence (2026-11-25, live, one account):**

  | Step | `onboardingStatus` | `learner` |
  |---|---|---|
  | Provisioned | `PENDING` | `null` |
  | `fullName` set | `COMPLETED` | `null` |
  | + `currentGrade` | `COMPLETED` | `{ visibility: PUBLIC, missingFields: [] }` |
  | `currentGrade` cleared | `COMPLETED` | `{ visibility: HIDDEN, missingFields: ["currentGrade"] }` |

- **Semantics:** `onboardingStatus` is account-level onboarding and depends only on a valid
  `fullName` (integration contract: "a valid fullName completes the profile"). Learner
  completeness is `learner.missingFields` / `visibility` (fullName **and** currentGrade).
  `learner` is `null` until a learner field is written, so there is no learner status at all
  before that. The Backend returns no percentage.
- **Impact:** a user with a name but no grade is `COMPLETED` and learner-incomplete at the
  same time. The FE showed both as "Profile completed" and "50% complete" (FE labelling
  defect, see `profile-service.md`).
- **Proposal:** document both states in the OpenAPI descriptions (what each gates), and
  return a learner status (`missingFields`, `visibility`) even when the extension does not
  exist yet, so clients do not derive it.


<a id="be-021"></a>
## BE-021 — Profile Service at `dev` HEAD does not start

- **Evidence (2026-11-29):** a HEAD build of `services/profile-service` fails at startup with
  `No default constructor found` for `adapter/out/storage/ObjectStorage`. The class has two
  constructors (lines 40 and 60) and neither is annotated. Commit `332b60d` removed the
  `@Autowired` that `10693c6` had. Unchanged on `origin/dev` `ed598a9`.
- **Impact:** Profile cannot run from the current source. Local FE acceptance (Phase 1, Phase 2A)
  ran against a `10693c6` build; there are no web, DTO or migration changes between the two.
- **Proposal:** restore `@Autowired` on the public constructor (line 40).
- **Re-checked (2026-11-30):** still reproduces. A clean `git archive HEAD` (`82ad3b4`) build of
  Profile fails with the same `No default constructor found`. `git diff 332b60d^ HEAD --
  services/profile-service` is exactly the two removed lines, so Phase 2C.1 ran Profile from a
  `332b60d^` build (no source modified). FE untouched.

<a id="be-022"></a>
## BE-022 — Identity `run-local.sh` profile rejected by the Kafka startup check

- **Evidence (2026-11-29):** `StartupConfigurationValidator` (commit `f05923e`) requires SASL_SSL
  unless every active profile is `local` or `test`. `run-local.sh` starts with `local-docs`, so
  Identity fails with "Production Kafka requires injected SASL credentials".
- **Workaround (configuration only):** `SPRING_PROFILES_ACTIVE=local` with the same
  `runtime.env`.
- **Proposal:** treat `local-docs` as a local profile, or update the runbook.
- **Re-checked (2026-11-30):** Identity built from HEAD (`82ad3b4`) starts with
  `SPRING_PROFILES_ACTIVE=local` and the same `runtime.env`; protected routes still answer 401
  without a token. The prebuilt `services/identity-service/target` jar (2026-11-20) predates
  `10693c6`, `f05923e` and `2c74a48`; Phase 2C.1 acceptance used the HEAD build.

<a id="be-023"></a>
## BE-023 — Marketplace publishes no opportunity created/updated event

- **Evidence (2026-11-29, live):** `marketplace.events.v1` received only
  `marketplace.offer.created`, `.offer.accepted`, `.offer.rejected` and
  `.opportunity.cancelled` (17 messages read from Kafka; same set in
  `contracts/events/marketplace-service/`). `MarketplaceEventJournal` has no create or update
  method.
- **Consumers waiting for events that never come:**
  - Feed `FeedService` lines 62–63 handle `marketplace.opportunity.created` / `.updated`.
  - Search `SearchProjectionConsumer` reads `search.opportunity.v1` with source
    `marketplace-service`; Marketplace produces nothing on that topic.
- **Impact:** new tutoring requests never appear in the Home feed, and
  `GET /api/v1/search/opportunities` has no data. Find Requests must use the Marketplace list.
- **Proposal:** add versioned `marketplace.opportunity.created` / `.updated` event contracts
  and the projection for Search, then publish them through the existing outbox.

<a id="be-024"></a>
## BE-024 — BACKEND_CONTRACT_GAP: Marketplace list and UI fields

- **Evidence (2026-11-29, live, HEAD build):**
  - `GET /api/v1/opportunities` returns a bare JSON array (no `hasNext` or total), newest
    first, `size` 1–50. Query filters (`subjectId`, `teachingMode`, …) are ignored.
    `/opportunities/mine`, `/offers/mine`, `/learning-relationships/mine` are unpaged.
  - An offer has only `message` (TEXT, unbounded; 20 000 characters → `201`). There is no
    proposed rate and no withdraw endpoint.
  - An opportunity has one `feeAmount` + `feeUnit`, not a min–max budget; `teachingMode` is
    `ONLINE | OFFLINE | BOTH`; statuses are `OPEN | CLOSED | CANCELLED`.
  - Responses carry user ids only (no poster name/avatar) and no applicant count. A
    relationship has no `opportunityId` (only `acceptedOfferId`).
  - `description` and `tutorRequirements` are unbounded. Lengths are counted in UTF-16 units
    (`String.length`), unlike Profile (code points).
  - No cross-field rules: `OFFLINE` without a location, `feeUnit` without `feeAmount`, and a
    past `expectedStartDate` are all accepted.
  - A tutor who already offered on a CLOSED request gets `409 DUPLICATE`, not
    `409 INVALID_STATE` (the duplicate check runs first).
- **Impact:** the current UI (budget range, offer rate, withdraw, applicant count, poster card,
  server-side filters, infinite list) has no contract. The FE may not invent these.
- **Proposal (owner decides):** page metadata and filters on the list; maximum lengths for
  `description`, `tutorRequirements` and offer `message`; decide whether offers carry a rate and
  whether withdraw exists; expose `opportunityId` on relationships; cross-field rules for mode
  vs location and fee.

<a id="be-025"></a>
## BE-025 — Skill validation is a no-op outside production

- **Evidence:** `SkillGrpcClientConfiguration` registers a validator that accepts everything
  unless `SKILL_GRPC_ENABLED=true`, which also needs mTLS material. The live test created
  opportunities with arbitrary UUIDs for `subjectId` and `gradeId` (`201`).
- **Impact:** locally, any UUID is accepted. The FE keeps subject and grade ids as constants
  (`'math'`, `'1'`), which are not UUIDs and would be rejected; it must load real ids from
  Skill (`/api/v1/subjects`, `/api/v1/grades`), which is not in the local runbook or edge.
- **Proposal:** a local Skill runbook (or seeded ids) and a documented local mTLS setup, so the
  validation path can be exercised before production.
- **Update (2026-11-29, Phase 2B):** verified for real locally. Skill (HEAD) ran with its gRPC
  listener and Marketplace (HEAD) with `SKILL_GRPC_ENABLED=true`, using a throwaway local CA
  (client SAN `spiffe://tutornet/marketplace-service`). Catalog ids → `201`; a random UUID or a
  deactivated subject → `422` `fieldErrors[0].field = "skill"`. The Skill catalog has no seed
  data: subjects and grades had to be created through the ADMIN API. The FE now reads the
  catalog (`GET /api/v1/subjects`, `/grades`); the local-runbook gap remains.

<a id="be-026"></a>
## BE-026 — No local runbook for Marketplace

- **Evidence:** `services/marketplace-service/compose.yaml` is a placeholder and `scripts/` is
  empty. Phase 2A ran it with a dedicated `postgres:18-alpine` container, the Profile Kafka
  broker, `SPRING_PROFILES_ACTIVE=local`, `SECURITY_MODE=JWT` and the Identity issuer/JWKS
  (see `integration/marketplace-service.md`).
- **Proposal:** add the service's local dependencies and a run script.

<a id="be-027"></a>
## BE-027 — Four services reject Identity access tokens (`typ: at+jwt`)

- **Evidence (2026-11-30, HEAD `86c7f4d` builds):** Identity issues access tokens with the JOSE header
  `typ: at+jwt`. Marketplace, Profile, Skill, Social Content and Feed configure
  `NimbusJwtDecoder.withJwkSetUri(...).validateType(false)` (Marketplace comments why) and accept
  them. `SecurityConfiguration` of **Notification, Review, Messaging and Search** does not, so the
  default type validation rejects every Identity token: the same token returned `200` from
  Marketplace and `401 UNAUTHORIZED` (`WWW-Authenticate: Bearer`) from Notification
  (`GET /api/v1/notifications/unread-count`), with `iss` and `aud` matching the configuration.
- **Impact:** no signed-in call to these four services can succeed; their FE integration is blocked
  (Notification API layer ready, UI patch kept in `integration/patches/`).
- **Proposal:** apply the Marketplace decoder setup (`validateType(false)` plus the explicit
  `at+jwt` type check in `tokenValidator`) to the four services.
- **Re-check (2026-11-30, after fetch):** no `validateType` change in the four services on
  `origin/dev`, `origin/integration/four-social-services` or their `feat/*` branches. Still open;
  `notification-ui-wiring.patch` stays unapplied.
- **Re-check (2026-12-01, after `git fetch`, `origin/dev` `5b65e75`):** no branch adds `validateType`
  (or another `typ` handling) to Notification's `SecurityConfiguration`; the service was last changed
  on 2026-11-25 (`c3ecc10`). Event wiring itself is in place: Marketplace publishes
  `marketplace.offer.created|accepted|rejected` to `marketplace.events.v1` and Notification consumes
  them (`OFFER_RECEIVED` → learner, `OFFER_ACCEPTED`/`OFFER_REJECTED` → tutor), and the API offers
  `GET /notifications`, `GET /notifications/unread-count`, `PATCH /notifications/{id}/read`,
  `POST /notifications/read-all`. Only the JWT decoder blocks the FE. The navbar badge, deep link to
  the request's Tutor Applications and polling stay unbuilt; no sample notifications were added.
- **Re-check (2026-12-03, Auth & Role audit):** unchanged. Messaging and Notification
  (`NimbusJwtDecoder.withJwkSetUri`) check issuer and audience but still reject `typ: at+jwt`. Review
  and Search build the decoder with `JwtDecoders.fromIssuerLocation(...)` and additionally skip the
  audience check (BE-031). Fixing BE-027 in Review and Search should add the audience validator too.

<a id="be-028"></a>
## BE-028 — BACKEND_CONTRACT_GAP: the email-change link uses the verification URL

- **Evidence:** `SmtpIdentityMail.send` builds `CHANGE_EMAIL` links from the same `verifyUrl`
  as `VERIFY_EMAIL` (`<verification-url>#token=…`), while the two tokens are confirmed by
  different endpoints (`POST /auth/verification/confirm` public; `POST /users/me/email-changes/confirm`
  with the signed-in session).
- **Required FE behavior:** open the link and confirm the email change.
- **Existing behavior / FE handling:** the verification page tries verification first, and on
  `INVALID_TOKEN` with a signed-in session tries the email-change confirmation (two real calls;
  nothing is assumed). Opened while signed out, the page shows the invalid-link message with a
  hint to sign in and reopen it.
- **Status:** the FE fallback is a workaround, not a contract solution.
- **Proposal:** a separate `IDENTITY_EMAIL_CHANGE_URL` (e.g. `/confirm-email-change#token=`), or a
  purpose marker in the link.

<a id="be-029"></a>
## BE-029 — Access tokens outlive logout and role revocation in most services

- **Evidence (2026-12-03, Auth & Role audit, local stack):** access tokens are RS256 JWTs with a
  10-minute lifetime (`access-ttl: 10m`) carrying `sid`, `auth_version` and `roles`. After
  `POST /auth/logout`, the same access token answered `401` from Identity (`/users/me`, `/auth/me`:
  Identity checks the session) but `200` from Marketplace (`GET /opportunities/mine`) and Skill
  (`GET /subjects`) until it expired. These services validate signature, issuer, audience, type and
  expiry only; they do not check `sid` or `auth_version`. Profile reads the current roles from
  Identity over gRPC for its role checks, so a revoked role takes effect there at once.
- **Impact:** after logout, a password change, an account lock or a role revocation, a copied
  access token keeps working for up to 10 minutes in those services, with the roles it was issued
  with. Refresh tokens are revoked correctly (refresh answers `401 INVALID_TOKEN`).
- **Decision needed (owner):** accept the 10-minute window as the design and record it in an ADR,
  shorten the access-token lifetime, or check `auth_version` / the session for sensitive operations
  (for example through the existing Identity access-context gRPC call, as Profile does).
- **FE:** no change: the FE already clears tokens on logout and on a failed refresh.

<a id="be-030"></a>
## BE-030 — Granting a role signs the user out instead of updating the session

- **Evidence:** `AccountUseCase.assignRole` calls `store.invalidate(user)`
  (`JdbcAccountStore.invalidate`): `auth_version` is incremented, every refresh token of the user is
  revoked and pending action tokens are consumed — for a grant as well as a revocation. The current
  access token keeps the old roles until it expires (BE-029); the next refresh then fails and the
  user has to sign in again to receive TUTOR.
- **Impact:** a learner who has just been made a tutor is signed out on every device without an
  explanation from the Backend, and only sees Tutor mode after signing in again.
- **FE handling (FIX-12):** a failed refresh now opens `/login?session=ended`, which explains that
  the session ended (for example after a change to the account roles) before asking to sign in.
- **Decision needed (owner, not changed by the FE):** keep revoking on *revocation*, but on a
  *grant* let the next refresh issue a token with the new roles (no family revocation); or keep the
  current policy and add a role-change notification so the FE can prompt a re-login.

<a id="be-031"></a>
## BE-031 — Review and Search do not check the token audience

- **Evidence:** `review-service` and `search-service` `SecurityConfiguration.jwtDecoder` return
  `JwtDecoders.fromIssuerLocation(properties.jwtIssuerUri())` with no extra validator. Spring's
  default validators check the issuer and timestamps only, so any token from the same issuer is
  accepted whatever its `aud` (Gateway, Marketplace, Profile, Skill, Messaging and Notification all
  require `aud` = `tutornet-api`). Today these services reject every Identity token anyway (BE-027).
- **Impact:** once BE-027 is fixed by changing only the type check, a token minted for another
  audience by the same issuer would be accepted.
- **Proposal:** use the Marketplace decoder setup (JWKS URI, `validateType(false)`, explicit
  `at+jwt` check, issuer + audience validators) in both services.

<a id="be-032"></a>
## BE-032 — Marketplace called Skill inside the transaction

- **Evidence (Backend audit 2026-12-02):** `OpportunityService.create()` called
  `skillValidation.validate` inside `@Transactional`; `update()` called it after
  `findByIdForUpdate` (row lock). With a slow Skill, a DB connection and the row lock were held for
  up to ~6 s (2 s deadline × 3 attempts).
- **Status (2026-12-03):** fixed on `origin/feat/marketplace-service` (`2656c93` "call Skill outside
  the transaction and row lock"). Not merged into `dev`; the local build (`6129ae1`) still has the old
  behaviour. Not runtime verified.

<a id="be-033"></a>
## BE-033 — Messaging depends on Firebase that no environment configures

- **Evidence:** `origin/feat/messaging-service` README: `POST /api/v1/chat-token` returns a token for
  Firebase `signInWithCustomToken`; clients read messages through a live Firestore listener on
  `conversations/{id}/messages` and keep their read marker in Firestore. Sending goes through
  `POST /conversations/{id}/messages`.
- **Impact:** even after BE-027 is merged, the FE cannot show messages without a Firebase project
  (web config for the client, service account for the service) in the local stack and deployment.
- **Needed (Infra + Messaging):** a Firebase project or emulator for local, its configuration in the
  local runbook, Gateway and local edge routes for the four endpoints.

<a id="be-034"></a>
## BE-034 — BACKEND_CONTRACT_GAP: matched learner and tutor cannot see each other's profile

- **Required FE behavior:** once a Learning Relationship exists (`GET /learning-relationships/mine`),
  the learner and the tutor can open each other's profile from My Learning / My Teaching, within the
  fields they are allowed to see.
- **Existing API behavior (read 2026-12-03, `services/profile-service`):** `GET /api/v1/tutors/{id}`
  and `GET /api/v1/learners/{id}` serve only a profile that is *published*:
  `AccessService.visibleOwner` (Identity must report the role) and `JpaProfileQueries.publicDetail`
  (`tutor_profiles` / `learner_profiles` row present and `Visibility` = `PUBLIC`: `fullName` plus
  `experienceYears` for a tutor, `currentGrade` for a learner). Otherwise `404 RESOURCE_NOT_FOUND`.
  The caller and any relationship are not considered.
- **Other APIs checked (2026-12-03), none usable:** `GET /profiles/{id}/avatar` (same published-only
  rule, `FileAccessService.view`); `GET /internal/v1/profiles/{id}` (service credential with
  `profile.projection.read` only; denied by the Gateway and the local edge); `/admin/profiles/**`
  (ADMIN only); Marketplace opportunities, offers and relationships carry user IDs only, no names;
  Search `/search/tutors` indexes published tutor profiles only and is blocked by BE-027; Identity
  exposes `/users/me` and admin endpoints only; Social Content has no profile fields.
- **Evidence (local stack, 2026-12-03):** learner `f9d6d400…` has relationships with tutors
  `0cc66ad9…` (200, published) and `57d7ceb3…` (`404`: no `fullName`, no `tutor_profiles` row).
  Tutors `57d7ceb3…` and `0cc66ad9…` get `404` for every matched learner (`f9d6d400…`, `8e6b03b4…`,
  `6677ec05…`, `9043e164…`): none has a `learner_profiles` row, three have no `fullName`.
- **Missing contract:** relationship-scoped read access, e.g. `GET /api/v1/tutors/{id}` and
  `/learners/{id}` answering 200 to a caller who has a Learning Relationship with that user (fields
  limited to what a matched partner may see), or a dedicated
  `GET /api/v1/learning-relationships/{id}/partner-profile`. Profile would need the relationship
  facts from Marketplace (event or gRPC); the FE must not combine data to get around the check.
- **FE handling (FIX-14):** View Profile (shared `ProfileLink`) is shown for every partner on My
  Learning, My Teaching, My Requests, Opportunity Detail and, for the poster, Find Requests; the
  profile page shows a neutral "profile not available" on 404 (the API does not say why). The card
  says "profile unavailable" only on 404 and "Couldn't load … profile" with Try again on any other
  error. No access check is bypassed.
- **Status:** Blocked until the Profile Service owner adds relationship-scoped access.

<a id="be-035"></a>
## BE-035 — BACKEND_CONTRACT_GAP: no API reads the viewer's follow state

- **Required FE behavior:** show Following / Follow consistently on Home, public profiles and My
  Network; list following, followers and connections on My Network.
- **Existing API (PR #93 `54e49a9`):** `PUT`/`DELETE /me/following/{userId}` and
  `GET /me/suggestions` only. The follow state reaches the Web solely as `followedAuthor` on Feed
  items.
- **FE handling (SOCIAL-04/05):** Follow is offered on Feed items and on suggestions only; public
  profiles show no Follow button (its state would be a guess); My Network lists stay
  *Not available yet*.
- **Proposed contract:** `GET /me/following`, `GET /me/followers` (paged, published cards), and
  `GET /me/following/{userId}` (204/404) or a `following` flag on the Profile summary.

<a id="be-036"></a>
## BE-036 — Feed sends Marketplace events to the DLT; the cause is not logged

- **Evidence (local `feed` runtime, 2026-12-03):** consumer group `feed-service-projection` was 44
  records behind on `marketplace.events.v1` and published them to `marketplace.events.v1.DLT`; the
  listener error is not in the log because logback fails with "The name 'requestId' has already been
  written" (the defect behind the Identity C04/A04 CI failures, PR #96/#97).
- **Impact:** opportunity items never reach the Feed projection. The Web Home is not affected (it
  reads Marketplace directly).

<a id="be-037"></a>
## BE-037 — PR #93 deployment blockers (re-checked on `54e49a9`)

- Gateway routes for `/feed`, `/me/following/{id}`, `/me/suggestions`, `/profiles/{id}/summary`,
  `/profiles/directory/lookup` and `/comments/{id}/like` exist only in the test runner `start.py`;
  the Web local edge has them for local runs.
- Feed `V3__create_feed_author_snapshots` is numbered below the applied optional `V300` (inbox on by
  default): an existing Feed database fails Flyway validation. A new database is fine.
- Feed's author lookup needs a machine token with `profile.feed-author.read`; the test runner signs
  one with the Identity private key (2 h). Identity issues no service tokens. Locally Feed runs
  without that adapter; names come from the Web's directory lookup.
- CI on PR #93: Trivy (Feed, Messaging, Notification base images), Identity C04/A04, Gitleaks.

<a id="be-038"></a>
## BE-038 — Marketplace: reads of an old OFFLINE request answered 422

- **Found (2026-12-03, local runtime of `feat/marketplace-service` `f9a66db`):** the new rule "province
  is required for OFFLINE teaching" was checked when a request was loaded, not only when one was
  submitted. One OFFLINE request stored before the rule (no province) made `GET /opportunities/mine`,
  `GET /opportunities/{id}` and `GET /opportunities/{id}/offers` answer `422` for its learner, so My
  Requests failed as a whole.
- **Fix:** `dbfd8ee` "load requests stored before the OFFLINE province rule": loading checks only what
  every stored request satisfies; `requireSubmittable()` (province for OFFLINE, description ≤ 2000,
  tutorRequirements ≤ 1000) runs on create and update. No migration; stored data unchanged.
- **Verified locally (2026-12-03, same database, not reset):** the three GETs answer 200; My Requests
  shows all 28 requests; editing the old request without a province → 422 and the request is unchanged;
  create OFFLINE without province → 422; update ONLINE → OFFLINE without / with province → 422 / 200;
  description 2001 → 422. The Web edit form asks for the province before sending (inline error).
- **Status:** RESOLVED_LOCAL. Closes when `dbfd8ee` is merged into `dev`.

<a id="be-039"></a>
## BE-039 — BACKEND_CONTRACT_GAP: chat read receipts and unread counts

- **Required FE behaviour:** mark a conversation read and show unread counts.
- **Existing behaviour:** `firestore.rules` lets a member write only `conversations/{id}/reads/{uid}`
  (`lastReadAt` = server time); ADR 0002 says unread counts come from it. There is no REST endpoint.
- **Gap:** the Web sends every chat write through REST and never writes Firestore, so it cannot record
  read state.
- **Proposed:** `PUT /api/v1/conversations/{id}/read` (Messaging writes `reads/{uid}`), or an explicit
  decision that this one client write is allowed.
- **Status:** Worked around in the Web (FIX-26, 2026-12-04): the Web writes only its own
  `reads/{uid}` (`lastReadAt` = server time), as the rules allow, and counts unread from it; verified on
  the real Firebase project. The deployed rules still need confirming (same as `tutor-net-feat-messaging`,
  not test mode). A REST endpoint is still the better contract (see BE-048).

<a id="be-046"></a>
## BE-046 — BACKEND_CONTRACT_GAP (P1): no presence

- **Required FE behaviour:** know whether a user is online, in the foreground, or on which devices
  (to show presence and to avoid notifying someone who is reading the chat).
- **Existing behaviour:** nothing stores online state, last seen or a heartbeat; Firebase is used for
  Auth (custom token) and Firestore only.
- **Proposed:** Realtime Database `status/{uid}/{connectionId}` with `onDisconnect`, mirrored to
  Firestore `presence/{uid}` {state, lastChanged} by a function; rules: only the owner writes.
- **Status:** Open. Not implemented in the Web.

<a id="be-047"></a>
## BE-047 — BACKEND_CONTRACT_GAP (P2): no push notifications

- **Required FE behaviour:** a phone or a closed browser gets a push for a new message or offer.
- **Existing behaviour:** in-app notifications only; no device-token API; `push_endpoints` /
  `push_deliveries` are deferred ("come with FCM push", notification V2 migration).
- **Proposed:** `POST/DELETE /api/v1/notifications/push-endpoints` {token, platform}; FCM delivery,
  skipped while the recipient is reading that conversation (needs BE-046); token removed on logout or
  when FCM reports it invalid.
- **Status:** Open. Not implemented in the Web.

<a id="be-048"></a>
## BE-048 — BACKEND_CONTRACT_GAP (P3): `NEW_MESSAGE` and the chat read state disagree

- **Required FE behaviour:** reading a conversation clears both the Messaging badge and its
  `NEW_MESSAGE` notification.
- **Existing behaviour:** `messaging.message.sent` creates or refreshes one unread `NEW_MESSAGE` per
  conversation; nothing marks it read when the chat is read (Firestore `reads/{uid}`).
- **Proposed:** `POST /api/v1/conversations/{id}/read` (Messaging writes `reads/{uid}` and publishes
  `messaging.conversation.read`; Notification marks that conversation's `NEW_MESSAGE` read), or no
  `NEW_MESSAGE` while the recipient is online (BE-046).
- **Status:** Open. The Web keeps the two counts separate.

<a id="be-049"></a>
## BE-049 — BACKEND_CONTRACT_GAP (P4): no conversation summary

- **Required FE behaviour:** unread badge and list preview from one listener.
- **Existing behaviour:** `conversations/{id}` holds only `members` and `createdAt`; the Web needs a
  read-state listener and an unread-messages query per conversation (2 × N listeners, up to 100
  documents each for a conversation never read).
- **Proposed:** on send, Messaging (Admin SDK) updates `conversations/{id}`: `lastMessageAt`,
  `lastMessage {senderId, preview}`, `unread.{uid}` (+1 for the recipient); reading sets
  `unread.{me} = 0` (narrow rule or the BE-048 endpoint). The Web then listens to
  `members array-contains me` only.
- **Status:** Open. FIX-28 keeps one set of listeners per session (no restart on page change).

<a id="be-050"></a>
## BE-050 — BACKEND_CONTRACT_GAP: read state cannot say "read up to message X"

- **Required FE behaviour:** mark read exactly the messages the person saw.
- **Existing behaviour:** rules require `lastReadAt == request.time`. A write queued offline commits
  at reconnect time, so messages that arrived meanwhile, unseen, would count as read; a message that
  lands between the snapshot and the write is also covered.
- **Proposed:** allow `lastReadAt` ≤ `request.time` and ≥ the stored value (or `lastReadMessageId`),
  so the client writes the `sentAt` of the newest message it displayed.
- **Status:** Open. The Web writes only while online and when the unread count comes from the server
  (not the offline cache), which removes the offline case; the small race remains.

<a id="be-051"></a>
## BE-051 — BACKEND_CONTRACT_GAP: no reason for a rejected tutor application

- **Required FE behaviour:** tell the applicant why the application was declined, so the resubmission
  fixes it.
- **Existing behaviour:** `POST /api/v1/admin/tutors/{userId}/verification` accepts only `status`;
  `GET /profiles/me` exposes `tutor.verificationStatus` only.
- **Proposed:** optional `reason` (≤ 500) on the decision, stored with it and returned to the owner as
  `tutor.verificationNote` (and in the event payload if Notification should send it).
- **Status:** Open. The Web says the application was not approved and asks to update and resubmit.


<a id="be-052"></a>
## BE-052 — BACKEND_CONTRACT_GAP: accounts registered before provisioning never get a profile

- **Found by:** FIX-31 (Become a Tutor stuck on "Loading your profile…").
- **Required FE behaviour:** every verified account can open its profile and apply to become a Tutor.
- **Existing behaviour:** `GET /api/v1/profiles/me` answers `409 PROFILE_NOT_READY` until the Identity
  user event provisions the profile (Kafka). Accounts created while Identity ran without the outbox /
  provisioning have no event in `platform_outbox_event`, so they stay `PROFILE_NOT_READY` for good
  (local data, 2026-12-04: 101 ACTIVE users without a `user_profiles` row, newest 20:04 UTC). New
  registrations on the unified runtime are provisioned in < 1 s.
- **Proposed:** a one-off Identity re-publish (backfill) of the user-created event for users without
  a profile, or Profile creating the row lazily on the first authenticated `GET /profiles/me`
  (idempotent on `userId`). No FE contract change.
- **Status:** Open (runtime data). The Web retries `PROFILE_NOT_READY` for about 30 s showing
  "Setting up your profile…", then an error with Try again; it never spins forever.
