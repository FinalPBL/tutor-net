# Backend issues found during FE integration

Each issue was reported by the FE, which does not change Backend code. Status was
checked against `origin/dev` `586bdae` on 2026-11-24 (BE-009 to BE-014 added the same day;
BE-018 to BE-020 added on 2026-11-25 during the Learner Profile integration). The Gateway
and Identity statuses were then reconciled against the merged Gateway changes in `dev`
(`3a4cb241`) and the final integration branch on 2026-11-25.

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
| [BE-008](#be-008) | Low | Verification link target is not set for the FE in local config | Identity Service | Open (local workaround applied 2026-11-25: verify and reset links use 5173) |
| [BE-009](#be-009) | High | No local runbook that runs real Identity + Kafka + Profile together | Identity + Profile | Open (env-only workaround verified) |
| [BE-010](#be-010) | Medium | No provisioning backfill: older accounts never get a profile | Identity + Profile | Open |
| [BE-011](#be-011) | Medium | Path collisions between services behind one Base URL | API Gateway (route registry) | Open |
| [BE-012](#be-012) | High | No self-service path to the TUTOR role | Identity Service | Open |
| [BE-013](#be-013) | Medium | Profile contract lacks fields the UI collects | Profile Service (+ Skill) | Open |
| [BE-014](#be-014) | Low | Profile and A04 runbooks are PowerShell-only | Profile Service / QA | Open |
| [BE-015](#be-015) | Medium | The Profile compose image `minio/minio` can no longer be pulled | Profile Service | Open (workaround) |
| [BE-016](#be-016) | Low | The local location seed has only one fixture location | Profile Service | Open |
| [BE-017](#be-017) | Low | Intermittent ~30 s Identity login latency | Identity Service | Open (monitoring) |
| [BE-018](#be-018) | Medium | Avatar links are signed URLs on the storage host, behind an extra authenticated call | Profile Service | Open (FE handles it) |
| [BE-019](#be-019) | Medium | Gateway does not route `GET /api/v1/users/me` or any Profile path | API Gateway | Configuration resolved — Runtime verification pending |
| [BE-020](#be-020) | Medium | BACKEND_CONTRACT_GAP: implausible names, education values and years are accepted; two completion states without a shared meaning | Profile Service | Open |
| [BE-021](#be-021) | High | Marketplace create-request FE shape does not match the published UUID/fee contract | Marketplace Service + FE contract owners | Open |
| [BE-022](#be-022) | High | Messaging local fixture and DB persistence proof are still unavailable | Messaging Service + local runtime owner | Open |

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
- **Tutor capability editor:** authenticated tutors use their session subject for
  Skill capability reads and owner writes. The editor requires the exact Skill
  routes and catalog reads at the edge. ADMIN capability changes use the separate
  operations in the Skill OpenAPI contract.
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
## BE-021 — FRONTEND_CONTRACT_INPUT: Marketplace catalog and single-fee UX

- **Evidence:** `src/features/create-tutor-request/api/skillCatalogApi.js` now reads the
  active Skill subject/grade catalogs, and `createOpportunity.js` maps production creates
  and updates to the published Marketplace payload.
- **Published Backend contract:**
  `services/marketplace-service/src/main/java/com/tutornet/marketplace/adapter/in/web/OpportunityController.java`
  exposes `POST /api/v1/opportunities`. Its `CreateOpportunityRequest` requires UUID
  `subjectId` and `gradeId`, `feeAmount`, `feeUnit`, and the contract's location/mode/
  schedule fields. It does not accept the FE string IDs or `{min,max}` rate shape.
- **Impact:** the form still presents a min/max budget range, while the published API
  accepts one `feeAmount`; unequal ranges are rejected explicitly rather than collapsed.
- **Required owner input:** decide whether the UI should become a single fee input or a
  future range contract should be approved. No backend endpoint is missing for the current
  single-fee mapping.

<a id="be-022"></a>
## BE-022 — Messaging local functional fixture and persistence proof

- **Evidence:** the FE now uses the real Firebase custom-token path and the
  server-authoritative messaging endpoints; its runtime demo store and local mutation
  path were removed. Canonical source defines `POST /api/v1/chat-token`, authenticated
  conversation/message operations, and Firebase member-only reads.
- **Remaining gap:** no approved local Identity JWT plus real member conversation fixture
  was available in this task, so DB read-after-write, event, and Firebase rule/index
  deployment parity remain unverified.
- **Required owner input:** a sanitized approved local fixture/account and local
  Gateway/services run proving chat-token issuance, member read, server message
  persistence, refresh, and denied direct client writes. Mock HTTP and fixture arrays
  cannot close this issue.

- **BE-023 — Feed/Search snapshots and Scheduling→Review event validation:** Canonical source contains Feed REST plus five projection consumers and Search REST/rebuild plus five-topic projection consumption, but upstream snapshot delivery and runtime/DB E2E are not verified. The Scheduling→Review path exists; its first backend fix is strict validation that only completed Review events advance the path. The Web remains `BLOCKED` until a published FE contract and real local persistence/event evidence are available.

