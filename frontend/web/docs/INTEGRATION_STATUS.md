> **UI Freeze — 2026-12-04.** UI-00–09 source is frozen on `integration/fe-social-pr93`.
> See [UI_FREEZE.md](UI_FREEZE.md) for precise checkpoints/evidence and
> [CLAUDE_CODE_HANDOFF.md](CLAUDE_CODE_HANDOFF.md) for the next stage. No FE–BE integration
> or new service activation was performed by UI-09. The older inventory below is historical,
> not a new claim of live service verification.

# FE–BE integration status (13 microservices)

As of 2026-11-30, Wave 0 and FIX-14 to FIX-16 updates 2026-12-03 · branch `integration/fe-be-v2`. The service inventory comes from
`services/README.md`; Backend problems are listed in [BACKEND_ISSUES.md](BACKEND_ISSUES.md).

**Status legend**

| Status | Meaning |
|---|---|
| **INTEGRATED & VERIFIED** | FE calls the real API and the Selenium E2E cases for it passed against the real service (local stack via the local edge unless stated) |
| **INTEGRATED BUT UNVERIFIED** | FE calls the real API, but no passing E2E run against the real service backs it yet |
| **MOCK** | The screen exists but reads or writes FE mock data (`*Store`, `*Api` mocks) |
| **UNAVAILABLE** | Wave 0 (2026-12-03): the screen keeps its layout and says the feature is not available yet; it shows no sample data and calls no API |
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
| 01 | identity-service | Yes | **INTEGRATED & VERIFIED** (local; Gateway routes verified) | Register, login (email or username), verification, resend, forgot and reset password, refresh, logout, change password, sessions (sign out one / others / everywhere), **Account settings: sign-in methods, username (availability + change), email change (request, resend, confirm via the emailed link), disable account**; UI roles from the JWT | AWS HTTPS execution pending. Google sign-in/link: BLOCKED (no Google client ID configured for the FE). Email-change link shares the verification URL (BE-028). Admin APIs have no FE screen. [Details](integration/identity-service.md) |
| 02 | profile-service | Yes | **Learner + Tutor Profile integrated** (local, via local edge, 2026-11-30) | My Profile learner and tutor modes: Personal Information, avatar, Education, Learner completion, locations; Tutor: teaching details (create extension), teaching areas, rates (HOUR/SESSION/MONTH), experiences CRUD, certificates (multipart upload, metadata, replace file, delete, signed file link, request review again when REJECTED), verification status + request again when REJECTED, visibility/missing fields; public tutor profile `/tutors/:id` | No mock or fallback; tutor browser smoke PASS; disabled unsupported fields (BE-013: headline, achievements, availability not offered); BE-018/BE-019/BE-020; becoming a tutor still blocked (BE-012); `/tutor-profile` onboarding form is unlinked and still MOCK. [Details](integration/profile-service.md) |
| 03 | skill-service | Yes | Catalog reads + tutor capability: **INTEGRATED & VERIFIED** (2026-11-30) | Create Tutor Request and My Requests read subjects and grades; tutor My Profile reads/declares teaching pairs and named skills (`GET /api/v1/tutors/{id}/capabilities`, `PUT /teaching-pairs`, `PUT /skills`, `GET /api/v1/skills`); public tutor profile shows them | Marketplace → Skill gRPC (mTLS) verified locally; the catalogs need an ADMIN (BE-025; no admin screen) |
| 04 | social-graph-service | Not in this build (only `origin/feat/social-graph-service`, `origin/integration/four-social-services`; re-checked 2026-11-30 after fetch) | BLOCKED | My Network, People you may know: **UNAVAILABLE** (Wave 0); Follow buttons removed; Connections card shows no count | Needs the service merged into `dev` (its `feat` branch accepts `at+jwt`); follow is hidden on real posts |
| 05 | social-content-service | Yes | **INTEGRATED & VERIFIED** (local, 2026-11-30) | Home feed posts, composer (text + one image), likes, comments, delete own post | Author names only from public learner profiles (contract gap); PDF/visibility disabled; follow needs Social Graph (not in this build). [Details](integration/social-content-service.md) |
| 06 | marketplace-service | Yes | **INTEGRATED & VERIFIED** (local, 2026-11-30): create, My Requests, edit, close, Find Requests, detail, offers, accept/reject, learning relationships (filtered by the user's side since FIX-13) | All public Marketplace endpoints except `/internal`; UI roles and account mode from the JWT `roles` claim | Budget/rate, withdraw, poster/applicant info: BLOCKED (BE-024); Home/Search need opportunity events (BE-023). [Details](integration/marketplace-service.md) |
| 07 | scheduling-service | No (no branch on the remote, re-checked 2026-11-30) | BLOCKED | No scheduling UI | Service not instantiated; Tutor Availability, schedules and sessions wait for it |
| 08 | messaging-service | Yes (`/conversations`, `/chat-token`, REST send) | **INTEGRATED & VERIFIED** (local, 2026-12-04, `feat` `e464beb0` on Firebase `tutornet-dev`; not merged) | Messaging: real-time chat between matched Learner/Tutor | Baseline frozen on REST send. **BE-041 open:** `c796e571` (direct Firestore writes + `/notify`) must be agreed before merge. Gateway has no route yet. [SOCIAL-08](integration/social-pr93.md) |
| 09 | review-service | Yes (`/reviews`, `/tutors/{id}/reviews`, `/reputation`) | **BLOCKED** (BE-027 still on `feat/review-reputation-service` `5a52dcd6`, re-checked 2026-12-04; no review-eligibility owner) | Ratings: sample data | Rejects `typ: at+jwt`; reviews need `GET {REVIEW_ELIGIBILITY_URL}` that no service serves |
| 10 | notification-service | Yes | **INTEGRATED & VERIFIED** (local, 2026-12-04, `feat` `70e86834`; not merged) | Notifications: inbox, unread badge, mark read/all, 10 s polling | Offer/accept/chat events verified through Kafka. Gateway has no route yet. [SOCIAL-08](integration/social-pr93.md) |
| 11 | subscription-service | No (no branch on the remote, re-checked 2026-11-30) | BLOCKED (screen: MOCK) | No request quota enforced (SRS BR-12 undefined) | Service not instantiated |
| 12 | search-service | Yes (`/search/tutors`, `/search/opportunities`) | **BLOCKED** (re-checked 2026-12-04, `feat` `ce8acd95`: `at+jwt` accepted) | Find Tutors: **UNAVAILABLE**; Find Requests uses the Marketplace list | Tutor index needs PROFILE (`search.profile.v1`), AVAILABILITY (no Scheduling) and REPUTATION producers that do not exist. Opportunity search has no keyword and no area/price data, so it adds nothing over Marketplace; Elasticsearch not started |
| 13 | feed-service | Yes (`GET /api/v1/feed`, cursor) | NOT IMPLEMENTED (deferred) | Home reads Social Content posts and Marketplace requests directly | Ranking adds value only with follows (Social Graph) and opportunity events (BE-023); items would need one extra `GET /posts/{id}` each |

**Admin Dashboard (2026-12-01): INTEGRATED & VERIFIED locally** — users (status, roles, sessions), roles & permissions, tutor and certificate verification, subjects/grades/skills, Social Content moderation; ADMIN-only route guard; exact Gateway admin routes on the local edge. [Details](integration/admin-dashboard.md)

Summary (2026-11-30, after the account settings pass): integrated & verified locally — Identity (auth, password, sessions, username, email change, disable account), Profile (Learner + Tutor, public tutor profile, certificate review requests), Skill (catalog, teaching pairs, named skills), Marketplace (all public endpoints), Social Content (Home feed, composer, likes, comments, images). Blocked: becoming a tutor (BE-012), Notification/Review/Messaging/Search (BE-027, still open on every branch), Social Graph (not merged), Feed (needs Social Graph and BE-023), Google sign-in (no client ID). Not implemented in the backend: Scheduling, Subscription. Admin APIs (roles, verification decisions, catalogs) have no FE screen yet.

Multi-service local environment: `VITE_API_URL` points at the local edge
(`scripts/local-edge.mjs`, 127.0.0.1:8090), which routes exact contract paths to Identity
(`:8081`), Profile (`:8083`), Marketplace (`:8084`) and Skill catalog reads (`:8085`) and
denies everything else. Runbook:
[local-environment.md](integration/local-environment.md). Production target: the API Gateway.

Latest local acceptance (2026-11-30, Identity/Skill/Marketplace built from HEAD `82ad3b4`,
Profile from `332b60d^` because of BE-021): Selenium `RUN-20261130-123836` 80/81 PASS (REG-018
flaky, re-run `RUN-20261130-125248` 20/20 PASS); Vitest with Chrome 914 PASS, 2 pre-existing
FAIL (also failing on clean HEAD). Details: [marketplace-service.md](integration/marketplace-service.md#phase-2c1--my-requests-2026-11-30).

## Wave 0 — Frontend stabilization & cleanup (2026-12-03)

- **FIX-13:** My Learning / My Teaching and the sidebar card keep only the matches on the user's own
  side ([marketplace-service.md](integration/marketplace-service.md#fix-13--learning-relationships-filtered-by-the-users-side-2026-12-03)).
- **No user-facing sample data:** Messaging, Notifications, My Network, People you may know and
  Find Tutors keep their layout and show a *Not available yet* state (`shared/ui/molecules/FeatureUnavailable.jsx`);
  Follow buttons and the invented Connections count are gone; sample request ids (`/opportunity/opportunity-feed-*`)
  are Not Found. The real Notification API layer is kept for Wave 2.
- **Legacy code removed** (dependency-checked, no remaining importer): mock `createPost`,
  `uploadMedia`, `createTutorRequest`, feature `createOpportunity`, `mockDelay`; the sample
  conversation, inbox and feed stores; the legacy request page and its loader; `PostCard`,
  `HomeSidebar`, `RecommendedOpportunities`, `YourApplications`, `FollowButton`; the 3-step
  `/tutor-profile` setup that saved nothing (`/tutor-profile` now redirects to My Profile, where the
  Tutor Profile is managed in Tutor mode).
- **Still in the codebase, no longer rendered** (follow-up, not deleted in Wave 0): the sample
  opportunity/offer/post/network data layer in `entities/opportunity` (`opportunityApi`,
  `offerStore`, `opportunityStore`, `savedOpportunityStore`, `OpportunityCardBody`), `entities/post`
  (`postApi`, `postStore`), `entities/user/model/networkStore.js`, `widgets/opportunity-card/ui/OpportunityCard.jsx`
  and the legacy parts of `features/send-offer`. Already unused before Wave 0 and left alone:
  `features/apply-opportunity`, `features/opportunity-search`, `features/learner-dashboard`,
  `pages/home/index.js`, `app/App.css`.
- **Checks:** `npx eslint src tests` clean; `npx vite build` passed; Vitest: the affected files pass
  (one unintended full run: 900 passed, 12 skipped, 2 failed in `router.test.js` — both used the
  removed sample request loader; updated to a Marketplace UUID and passing). Browser smoke
  `e2e/selenium/smoke/wave0-smoke.mjs`: 12/12 PASS in Chrome. **Not verified:** Safari (WebDriver
  needs *Allow remote automation*, not enabled on this machine); the Find Tutors notice itself at
  runtime (the smoke account first meets the learner-profile gate).
- **Browser tests (`CHROME_BIN`):** `messaging-browser`, `notifications-browser` and `network-browser`
  were removed with the sample UIs they exercised; `accessibility-browser`, `composer-browser` and
  `account-menu-browser` were adapted. Run in Chrome, all three **fail — and fail identically on
  `37f1f92` (FIX-12) and `d380ca3` (before FIX-12)**: composer `Cannot read properties of null
  (reading 'focus')`, accessibility `Cannot read properties of undefined (reading 'click')`, account
  menu `never calls the backend` request count. Pre-existing, not caused by Wave 0; not fixed here.

## FIX-14 to FIX-16 — workspaces, layout and profile pages (2026-12-03)

Frontend only; no Backend, Gateway or infrastructure change.

- **FIX-14 My Learning / My Teaching:** one card per tutor/learner, counted as *matched requests*
  (never lessons); the three newest shown with *View All*; *View Request* per match; full names;
  Learning / Teaching Overview with two stat tiles and the latest match; the Connections card is
  hidden there; the learner sidebar no longer marks My Requests active on every page.
- **View Profile everywhere a person appears** (shared `entities/profile` `ProfileLink`): My Learning,
  My Teaching, My Requests, Opportunity Detail and, for the poster, Find Requests. It is never hidden
  on a 404; the Profile Service decides on the profile page. A 404 is shown neutrally ("profile
  unavailable" / "Profile not available"), a load error as "Couldn't load … profile" with Try again.
  Matched partners usually get 404: [BE-034](BACKEND_ISSUES.md#be-034) (**Blocked**, all Profile APIs
  re-checked; the new `/profiles/{id}/summary` of PR #93 is published-only as well).
- **FIX-15 layout and scroll:** shared `HomeLayout` rails stay pinned below the sticky navbar and scroll
  on their own only when taller than the window; `variant="workspace"` (Find Requests, My
  Applications) fills the viewport and scrolls only the list; Messaging fills the viewport (history
  scrolls, composer stays); the admin nav scrolls when needed.
- **FIX-16 profile pages:** `widgets/profile-page` gives My Profile (learner and tutor), the public
  tutor and learner profiles and Become a Tutor the same App Shell, identity card, sections and side
  column. Become a Tutor leaves the sign-in layout, shows *Coming soon* and submits nothing
  ([BE-012](BACKEND_ISSUES.md#be-012), **Blocked**); `TutorApplicationSlot` is where the real form goes.
  User-facing technical notes ("waiting for Backend support", "Not supported yet" rows) are gone.
- **Secret scanning:** the three test-only token strings that Gitleaks reported in FE files are now
  built at run time (`e2e/selenium/config.js` `unusableJwt`, the account-menu fixture); they decode to
  `{"sub":"x"}` / `{"sub":"user"}` with the literal signatures `invalid` / `signature`. Gitleaks
  v8.28.0 (`dir`, tracked `frontend/web` files): 3 findings before, none after.
- **Checks on the final version:** `npx eslint .` clean; `npx vite build` passed; full Vitest
  **916 passed, 9 skipped, 0 failed** (the skipped files are browser tests that need `CHROME_BIN`).
  Browser smokes in Chrome on the lightweight stack: `layout-smoke.mjs` PASS (21 routes × 4 sizes for
  learner, tutor and admin, account menu over a scrolled page), `fix14-smoke.mjs` PASS,
  `wave0-smoke.mjs` PASS (12 checks). `account-menu-browser` (with `CHROME_BIN`) still fails at the
  pre-existing "never calls the backend" request count noted above. **Not verified:** Safari (remote
  automation disabled); `auth-role-ux-smoke.mjs` (creates a new account, needs Kafka).
