# Marketplace Service — FE integration contract

Status (2026-11-30): **Phase 2D — every public Marketplace API the FE needs is integrated (local, via local edge).**

| Feature | Endpoint | Status |
|---|---|---|
| Create Tutor Request | `POST /api/v1/opportunities` | INTEGRATED & VERIFIED (MKT-001–004) |
| My Requests list, detail modal | `GET /api/v1/opportunities/mine` | INTEGRATED & VERIFIED (MKT-005–010) |
| Edit Request | `PUT /api/v1/opportunities/{id}` | INTEGRATED & VERIFIED (MKT-011) |
| Close Request | `POST /api/v1/opportunities/{id}/cancel` | INTEGRATED & VERIFIED (MKT-012) |
| Find Requests (TUTOR) | `GET /api/v1/opportunities?page&size` | INTEGRATED & VERIFIED (MKT-013); filters are client-side on loaded pages |
| Request detail (real ids) | `GET /api/v1/opportunities/{id}` | INTEGRATED & VERIFIED (MKT-014/015) |
| Send offer, My Applications | `POST /api/v1/opportunities/{id}/offers`, `GET /api/v1/offers/mine` | INTEGRATED & VERIFIED (MKT-014) |
| Offers on my request, accept / reject | `GET /api/v1/opportunities/{id}/offers`, `POST /api/v1/offers/{id}/accept`, `/reject` | INTEGRATED & VERIFIED (MKT-015) |
| Learning relationships | `GET /api/v1/learning-relationships/mine` | INTEGRATED & VERIFIED (MKT-015; ids and date only, BE-024) |
| Home feed request cards, mock-id detail page | — | MOCK (feed needs opportunity events, BE-023) |
| Withdraw offer, offer rate, budget filter, rate sort, poster/applicant info | — | BLOCKED (no contract, BE-024) |

Backend issues: BE-023 to BE-026 in [BACKEND_ISSUES.md](../BACKEND_ISSUES.md). Gateway
runtime routing is still unverified (BE-019); everything above is local acceptance only.

## Runtime under test

| Item | Value |
|---|---|
| Source | `integration/fe-be-v2` `82ad3b4` (Marketplace source identical to `origin/dev` `ed598a9`) |
| Build | `mvnw -o -DskipTests package` from a `git archive HEAD` copy: SUCCESS |
| Run | `:8084`, `SPRING_PROFILES_ACTIVE=local`, `SECURITY_MODE=JWT`, issuer/JWKS = Identity `:8081`, audience `tutornet-api` |
| Database | dedicated `postgres:18-alpine` (`127.0.0.1:55436`); Flyway V1, V2, V200 (outbox) applied |
| Kafka | Profile local broker `localhost:59094`, `KAFKA_ENABLED=true`, `OUTBOX_ENABLED=true` |
| Skill gRPC | disabled (default); no-op validator (BE-025) |
| Health | `/actuator/health` → `UP`; 0 ERROR log lines |
| `MarketplaceFlowIT` | 7/7 pass (Testcontainers PostgreSQL) |
| Live API script | 85/85 checks pass (1 Learner, 1 second Learner, 1 Tutor+Learner, 1 Tutor-only) |

Phase 2A only: at that time the local edge denied Marketplace paths. Since Phase 2B the edge
routes the public Marketplace paths (see [local-environment.md](local-environment.md)); the
Gateway route table exists only as configuration
(`infrastructure/kubernetes/ops2/gateway/workload.yaml` lines 109–120, BE-019).

Test accounts: TUTOR is granted only by an admin (BE-012). The local Identity DB was
bootstrapped with one ADMIN through `services/identity-service/scripts/bootstrap-admin.sql`,
which then granted TUTOR through `PUT /api/v1/admin/users/{id}/roles/TUTOR`.

## Endpoints

All endpoints need an Identity JWT. Errors are RFC 9457 `application/problem+json` with
`code`, `detail`, `requestId`, and `fieldErrors[{field, code, message}]` for field errors.

| Method | Endpoint | Role | Request | Response | Errors (verified) |
|---|---|---|---|---|---|
| POST | `/api/v1/opportunities` | LEARNER | Opportunity body | `201` Opportunity | 401, 403 `FORBIDDEN`, 422 `VALIDATION_FAILED` + field, 400 `MALFORMED_JSON` (bad enum/date), 503 `DEPENDENCY_UNAVAILABLE` (Skill, when enabled) |
| GET | `/api/v1/opportunities?page&size` | any | `page` ≥ 0 (default 0), `size` 1–50 (default 20) | `200` array of OPEN, newest first; **no page metadata, no filters** | 401, 422 page/size |
| GET | `/api/v1/opportunities/mine` | LEARNER | — | `200` array (all statuses, unpaged) | 401, 403 |
| GET | `/api/v1/opportunities/{id}` | any | — | `200` Opportunity (any status) | 400 bad UUID, 404 |
| PUT | `/api/v1/opportunities/{id}` | owner LEARNER | full Opportunity body (replace) | `200` Opportunity | 403 not owner, 409 not OPEN, 422 |
| POST | `/api/v1/opportunities/{id}/cancel` | owner LEARNER | — | `200` Opportunity `CANCELLED`; pending offers → REJECTED | 403, 404, 409 |
| POST | `/api/v1/opportunities/{id}/offers` | TUTOR | `{ message? }` or no body | `201` Offer `PENDING` | 403 role or own request, 404, 409 `DUPLICATE`, 409 `INVALID_STATE` (CLOSED/CANCELLED) |
| GET | `/api/v1/opportunities/{id}/offers` | owner LEARNER | — | `200` array of Offer | 403 (other learner, tutor), 404 |
| GET | `/api/v1/offers/mine` | TUTOR | — | `200` array of Offer (unpaged) | 403 |
| POST | `/api/v1/offers/{id}/accept` | owner LEARNER | — | `201` Relationship; others PENDING → REJECTED; opportunity → CLOSED | 403, 404, 409 `INVALID_STATE` |
| POST | `/api/v1/offers/{id}/reject` | owner LEARNER | — | `200` Offer `REJECTED` | 403, 404, 409 |
| GET | `/api/v1/learning-relationships/mine` | any | — | `200` array of Relationship (as learner or tutor) | 401 |
| GET | `/internal/v1/chat-eligibility?userA&userB` | caller must be A or B | — | `200 { eligible }` | 403. Internal: for Messaging, not routed by the Gateway |

### Opportunity body

| Field | Type | Required | Rule (server) |
|---|---|---|---|
| `subjectId`, `gradeId` | UUID | yes | Skill ids; existence checked only when Skill gRPC is enabled |
| `title` | string | yes | trimmed, not blank, ≤ 255 |
| `description` | string | yes | trimmed, not blank, **no maximum** |
| `teachingMode` | enum | yes | `ONLINE`, `OFFLINE`, `BOTH` (unknown value → 400) |
| `province`, `district` | string | no | ≤ 100; blank → null |
| `onlinePlatform` | string | no | ≤ 255 |
| `sessionsPerWeek` | integer | no | > 0 |
| `tutorRequirements` | string | no | no maximum |
| `feeAmount` | number | no | ≥ 0, ≤ 10 integer digits, ≤ 2 decimals; requires `feeUnit` |
| `feeUnit` | enum | with `feeAmount` | `HOUR`, `SESSION`, `MONTH` |
| `feeNegotiable` | boolean | no | default false |
| `expectedStartDate` | `YYYY-MM-DD` | no | no range rule (past dates accepted) |
| `timePreferences` | array of `{ dayOfWeek, startTime, endTime }` | no | `MONDAY`…`SUNDAY`, `HH:mm:ss`, start < end; duplicates collapse |

Response adds `id`, `learnerUserId`, `status` (`OPEN | CLOSED | CANCELLED`), `createdAt`,
`updatedAt`. Offer: `id, opportunityId, tutorUserId, message, status (PENDING | ACCEPTED |
REJECTED), createdAt, updatedAt`. Relationship: `id, learnerUserId, tutorUserId,
acceptedOfferId, createdAt`.

Lengths are counted in UTF-16 units. The FE must not add rules the server lacks (no
minimum length, no future-date rule); proposals are listed in BE-024.

## Service links (2026-11-29)

| Link | State |
|---|---|
| Marketplace → Kafka `marketplace.events.v1` | **Working**: outbox rows `PUBLISHED`; 17 events read from the topic |
| Marketplace → Skill (gRPC) | Code exists; **disabled by configuration** locally (needs mTLS); no-op validator |
| Marketplace → Notification | Consumer code exists for offer created/accepted/rejected; envelope fields match; Notification not run |
| Marketplace → Feed | **Contract gap**: Feed expects `opportunity.created/updated`, never published (BE-023) |
| Marketplace → Search | **Not implemented**: Search reads `search.opportunity.v1`, no producer (BE-023) |
| Messaging → Marketplace | Code calls `/internal/v1/chat-eligibility` with the user JWT; endpoint verified live; Messaging not run |

## FE work for Phase 2B–2G (proposal)

- Local edge: route the Marketplace paths above (not `/internal/**`) to `:8084`.
- Skill ids: load subjects and grades from Skill instead of `shared/constants`.
- `entities/opportunity`: replace `opportunityApi`, `opportunityStore`, `offerStore` with
  TanStack Query calls; map `BOTH`/`CLOSED`/`CANCELLED`; drop `MATCHED`, `WITHDRAWN`,
  applicant count and rate range until the contract has them.
- `features/create-tutor-request`: add `title`, single fee + unit, time windows; mirror the
  rules above; map `fieldErrors`.
- `features/send-offer`, `features/apply-opportunity`: message only (no rate).
- Learner offer list with accept/reject; `pages/my-applications` from `/offers/mine`.
- Find Requests and Home: the Marketplace list (no server filters) until BE-023/BE-024.

## Phase 2B — Create Tutor Request (2026-11-29)

### FE modules

| Layer | File | Role |
|---|---|---|
| Edge | `scripts/local-edge.mjs` | Marketplace public routes → `:8084`, Skill catalog reads → `:8085`; `/internal`, admin, client-logs denied |
| Skill | `src/entities/skill/*` | `GET /api/v1/subjects?activeOnly=true`, `/grades?activeOnly=true`; only ACTIVE entries with a canonical UUID are offered |
| Marketplace | `src/entities/opportunity/api/marketplaceApi.js` | create, get, mine (shared Axios client, AbortSignal) |
| Contract | `src/entities/opportunity/model/marketplaceContract.js` | enum mapping (UI `HYBRID` ↔ `BOTH`), request builder, response normalizer |
| Errors | `src/entities/opportunity/model/marketplaceErrors.js` | 400/401/403/404/409/422/429/503/network messages; `fieldErrors` → form fields (`skill` → subject + grade, `timePreferences` → times) |
| Queries | `src/entities/opportunity/model/marketplaceQueries.js` | keys `['marketplace', userId, …]`; create mutation (no retry, no mock fallback); session change aborts and clears |
| Form | `src/features/create-tutor-request/model/opportunityForm.js`, `ui/CreateOpportunityModal.jsx` | validation and modal; `CreateTutorRequestModal` creates through the API and keeps the existing local editor (`EditTutorRequestModal`) for editing |

### Field rules

| Field | UI | Required | Rule | Source |
|---|---|---|---|---|
| Subject, Grade | select from the Skill catalog | yes | must be an id the catalog returned; server re-validates over gRPC (`skill` 422) | BE |
| Title | text + counter | yes | trimmed, not blank, ≤ 255 (`maxLength` 255) | BE (new field in the UI) |
| Teaching mode | Online / Offline / Hybrid | yes | `ONLINE`, `OFFLINE`, `BOTH` | BE |
| Province or city, District | shown for Offline/Hybrid | no | ≤ 100 each; hidden → not sent | BE |
| Online platform | shown for Online/Hybrid | no | ≤ 255; hidden → not sent | BE |
| Budget min–max | existing range | yes (existing) | min ≥ 0, max > 0, min ≤ max — **not sent** (no contract field) | FE existing, pending decision |
| Preferred days × times | chips | yes (existing) | each day × time becomes one window `HH:mm:ss`, start < end | FE existing (BE optional) |
| Description | textarea + counter | **yes** (was optional) | trimmed, not blank; ≤ 500 | BE required; 500 is FE existing (BE unbounded) |

Errors appear under the field (red border, `aria-invalid`, `aria-describedby`) after blur or
the first submit, and update while typing. Invalid data is never sent; a second click while
posting is ignored; the form keeps every value when the API fails. Lengths are trimmed UTF-16
units, as the server counts them.

### Not decided (needs product approval)

1. Budget: the UI range has no contract field. Options: one fee + unit + negotiable (contract
   today), wait for a range in the contract, or remove the budget from the form.
2. Description ≤ 500 (FE) vs unbounded (BE); days/times required (FE) vs optional (BE).
3. New rules not in BE: location required for Offline/Hybrid; start date not in the past;
   optional fields `sessionsPerWeek`, `tutorRequirements`, `expectedStartDate`, `feeNegotiable`
   are not in the form.
4. A created request is not shown in My Requests, Home or Find Requests (mock lists) until those
   screens read the Marketplace API.

### FE gap found (fixed in Phase 2C.1)

In Phase 2B the FE did not take roles from the token, so a TUTOR-only account saw "Create
request" and only the Backend's 403 stopped it. Phase 2C.1 reads the `roles` claim of the
Identity access token (`entities/session/model/sessionRoles.js`): the create entry points and My
Requests are offered only with LEARNER. The Backend remains the authority (MKT-004 posts directly
with a TUTOR token and gets 403); the 403 message stays in the form for stale tokens.

### Test results (2026-11-29)

- Vitest (Chrome, serial): 876 pass, 2 fail — the known baseline (`post-header-layout`
  Find Requests toolbar, `sidebar-navigation-browser`). New: `tests/marketplace-create.test.js`
  (48), `tests/local-edge.test.js` (51 incl. Marketplace/Skill routes), `composer-browser`
  (catalog failure + retry, server `skill` error under Subject, data kept, triple click = one POST).
- Selenium `07-marketplace` against the real stack: MKT-001 create + reload + `GET` persistence,
  MKT-002 client validation (0 POST), MKT-003 real 422 from Skill validation then one 201 after a
  triple click, MKT-004 TUTOR-only account → 403 — 4/4 PASS.

## Phase 2C.1 — My Requests (2026-11-30)

### Scope

`GET /api/v1/opportunities/mine` drives My Requests (list, status filter, search, overview and the
details modal). Nothing else was integrated: Edit and Close stay disabled (`PUT /{id}`,
`/{id}/cancel` are NOT IMPLEMENTED), Find Requests, Home and offers stay MOCK.

| Layer | File | Role |
|---|---|---|
| Session roles | `src/entities/session/model/sessionRoles.js` | `roles` claim of the Identity access token → UI roles (LEARNER, TUTOR); no mock or stored preference |
| Query | `src/entities/opportunity/model/marketplaceQueries.js` | `useMyOpportunities`: key `['marketplace', <token sub>, 'opportunities', 'mine']`, disabled without LEARNER, newest first, 4xx not retried, no mock fallback; `bindMarketplaceSession` aborts and drops the cache on every session change |
| Errors | `src/entities/opportunity/model/marketplaceErrors.js` | `getMyOpportunitiesErrorMessage` (load wording; the create messages are not reused) |
| View | `src/pages/my-requests/model/requestView.js` | Backend data only; absent values read "Not specified"; subject/grade names from the Skill catalog, inactive ones "(no longer offered)" |
| UI | `src/pages/my-requests/ui/*` | loading (`role=status`), error with Try again (`role=alert`), empty, no-match, "Learner role required" states; Edit/Close disabled |

### Verification against the contract (live, 2026-11-30)

| Check | Result |
|---|---|
| `GET /opportunities/mine` LEARNER (ADMIN+LEARNER account) | 200, array |
| same, TUTOR-only token | 403 `FORBIDDEN` (FE never calls it: MKT-008) |
| same, no token / malformed token | 401 `UNAUTHORIZED` |
| `GET /subjects?activeOnly=true`, `/grades?activeOnly=true` | 200, 7 subjects, 14 grades (all ACTIVE) |
| JWT `roles` | ADMIN account `[ADMIN, LEARNER]`, tutor account `[TUTOR]` |

### Results

Runtime: Identity, Skill and Marketplace built from HEAD `82ad3b4` (`git archive`, outside the
repository); Profile from `332b60d^` (BE-021); Skill gRPC over mTLS with a throwaway local CA;
Kafka, Mailpit, PostgreSQL containers; local edge `:8090`; Vite `:5173`.

| Run | Scope | Result |
|---|---|---|
| `RUN-20261130-112344` | 07-marketplace (Identity 2026-11-20 jar) | 8/10 — MKT-001 503 (see below), MKT-004 outdated expectation |
| `RUN-20261130-112815` | 07-marketplace, after the MKT-004 update | **10/10 PASS** |
| `RUN-20261130-113109` | full suite (Identity 2026-11-20 jar) | 80/81 — PRO-003 flaky |
| `RUN-20261130-123836` | **full suite, all services HEAD** (Profile `332b60d^`) | **80/81 PASS** — MKT-001–010 all PASS; REG-018 flaky |
| `RUN-20261130-125248` | 02-register re-run on the HEAD stack | **20/20 PASS** (REG-018 PASS) |

Unit and component tests: `npx vitest run` 904 pass, 12 skipped (no `CHROME_BIN`); with
`CHROME_BIN` 914 pass, 2 fail (`post-header-layout` Find Requests toolbar,
`sidebar-navigation-browser`); both also fail on a clean `git archive HEAD` copy (pre-existing).
`npx eslint .` clean; `npx vite build` succeeds.

### Changes in this phase

- **MKT-004 updated (behaviour change, not to make it pass):** the TUTOR-only UI no longer offers
  the create form, so the test now asserts that, plus a direct `POST` with the TUTOR token →
  `403 FORBIDDEN` and nothing stored.
- **Error wording fixed:** My Requests reused the create messages and stripped "not posted" with a
  regex, which left "unavailable.; please try again" for 503 and "while posting your request" for
  502/500. It now uses `getMyOpportunitiesErrorMessage` (unit-tested).

### Observations (not FE defects, not confirmed Backend defects)

- **MKT-001, first run:** the first `POST /opportunities` after starting Skill and Marketplace
  together took 10.4 s and answered `503 DEPENDENCY_UNAVAILABLE`; the FE showed the 503 message
  and kept the form. Later POSTs took 0.3–0.8 s. Not reproduced after restarting Marketplace
  alone or Skill alone (first POST 226 ms / 637 ms, `201`). Likely the gRPC channel's reconnect
  backoff when Marketplace started before Skill listened. Start Skill first.
- **PRO-003 (flaky, pre-existing test race):** `b.type()` uses Selenium `clear()`, which React does
  not see; a re-render (e.g. `/locations` resolving) restores the old name and `sendKeys('   ')`
  appends, so a valid name is saved (`PATCH 200`). Failed 2 of 4 runs. Proposed fix: clear through
  the native value setter plus an `input` event, like the `setText` helper of 07-marketplace.
- **REG-018 (flaky):** the screenshot shows an empty form and no `/api` call was made (the form
  was not filled before submit); passed on re-run against the same Identity.
- Two other one-off failures (PRO-013, PRO-017 in `RUN-20261130-115438`) were Chrome
  disconnects (`invalid session id`), not assertions.

## Phase 2C.2 / 2D — Edit, Close, Find Requests, Offers, Relationships (2026-11-30)

### Decisions applied (no contract change)

- **PUT replaces the whole request.** The editor reuses the create form; fields the form cannot
  edit (`sessionsPerWeek`, `tutorRequirements`, `feeAmount`/`feeUnit`/`feeNegotiable`,
  `expectedStartDate`) are sent back unchanged. Stored time windows the day × time chips cannot
  show stay unchanged unless the learner picks new days and times.
- **Close** asks for confirmation (pending offers are declined by the server) and then hides
  Edit/Close; 404/409 refresh the list.
- **Account mode follows the JWT `roles` claim** (it was always Learner before). A TUTOR-only
  account is in Tutor mode; LEARNER+TUTOR defaults to Tutor (existing rule) and can switch. The
  mode preference is kept per token subject.
- **Find Requests:** newest first only (no rate to sort by); subject, grade, mode, location and
  schedule filters and search run on the pages loaded so far (no server filters, BE-024) and say
  so; budget filters are shown disabled with the reason; "Include closed" is hidden (the list is
  OPEN only). Skill ids map to the existing filter ids through the Skill `code`.
- **Detail page:** `/opportunity/{uuid}` uses the real API; non-UUID ids (mock Home feed) keep the
  legacy page.
- **Offers:** message only. FE keeps its existing rules (required, ≤ 500); the server accepts an
  empty or unbounded message. No rate field and no withdraw (BE-024). Tutors and learners are
  shown by a short id because offers and relationships carry user ids only (BE-024).

### Smoke results

| Run | Scope | Result |
|---|---|---|
| `RUN-20261130-134836` | 07-marketplace incl. MKT-011/012 | **12/12 PASS** |
| `RUN-20261130-140104` | 07-marketplace incl. MKT-013–015 | **14/15 PASS** — MKT-008 expected the old "Learner role required" page; updated to the role-aware redirect |
| `RUN-20261130-151541` | **07-marketplace, final code (MKT-001–015)** | **15/15 PASS** |

Vitest with Chrome: 917 pass, 2 pre-existing fail (`post-header-layout`,
`sidebar-navigation-browser`). ESLint clean, `vite build` succeeds.

## FIX-07 — Tutor Applications on My Requests (2026-12-01)

- Each request card has a **Tutor Applications** section under the request details:
  total offers and PENDING count (`GET /opportunities/{id}/offers`), up to three applicants with
  the public Tutor Profile name and photo (`GET /tutors/{id}`; "Tutor (profile not public)" on 404)
  and their offer status, **Review Offers (n)** (solid TutorNET red while the request is OPEN),
  "No applications yet", and **Successfully matched** with the accepted tutor and View Profile.
- **Awaiting Reply** filter: OPEN requests with at least one PENDING offer. The page reads every
  request's offers through `useOffersForOpportunities`, which shares the cache entries of
  `useOpportunityOffers` (30 s `staleTime`), so a card and the filter never load the same offers
  twice; Accept/Reject invalidate them.
- No "New" label: the Marketplace has no read state for offers.
- Smoke (`e2e/selenium/smoke/manual-fixes-smoke.mjs`, live stack): PASS — no applications, one
  awaiting reply with the tutor listed, Awaiting Reply (1), Review Offers (1), Successfully matched
  with the tutor's name after Accept.

### FIX-07 revision (2026-12-01)

- The card shows **one line**: `Tutor Applications (n) ›` and the PENDING count ("k awaiting reply"),
  or "No applications yet", or "Successfully matched · <tutor name>". No applicant list on the card,
  so its height no longer depends on the number of offers.
- `Tutor Applications (n)` opens the request page at `#tutor-offers`; the offers section scrolls
  into view once loaded. Awaiting Reply, the shared offers cache and the APIs are unchanged.
- Learning relationships (sidebar) show one row per tutor (learner, for tutors), with the number of
  matches and the latest date. Display grouping only; every relationship stays as returned.
- Navbar: the Messaging and Notifications icons no longer show counts from the local sample stores
  (Notification and Messaging are blocked by BE-027).
- Smoke (`manual-fixes-smoke.mjs`, live stack): PASS, including the one-line card, the
  `#tutor-offers` deep link, one sidebar row per tutor and the navbar without counts.

## FIX-09 — Learning Workspace (2026-12-01)

- **My Learning** (`/my-learning`, Learner mode) and **My Teaching** (`/my-teaching`, Tutor mode) in
  the navbar; `RequestRoleGuard` by active mode, ADMIN sent to `/admin` by `Protected`.
- Data: `GET /learning-relationships/mine`, grouped by the other person
  (`groupRelationshipsByPerson`, display only — every relationship stays listed under its person),
  public Tutor/Learner Profile for name and photo (404 → "profile not public").
- *View details* lists each relationship. Its request, subject, grade, fee and offer message are
  shown only when an offer with the relationship's `acceptedOfferId` is known
  (tutor: `GET /offers/mine`; learner: offers of their CLOSED requests, same cache as My Requests).
  Otherwise "The request of this match is not available from the API" (no guess, BE-024).
- Loading, empty (with a link to My Requests / Find Requests) and error (Try again) states.
  No schedule, sessions, chat or review buttons (no API).
- The Learning relationships sidebar (My Requests, Your Applications, tutor My Profile) is an
  overview: number of tutors/learners and matches, the latest match, **View All**.
- Your Applications: an ACCEPTED offer has **Go to My Teaching** (`/my-teaching#person-<learner>`).

## FIX-10 — Request page redesign (2026-12-01)

- Status pill (Open for offers / Matched / Cancelled), larger title, icon tiles for Subject, Grade,
  Teaching mode, Location, Preferred times, Tuition fee (plus Sessions per week and Expected start
  when present); optional facts without data are hidden. Right rail: *Request progress*
  (posted → offers → matched / cancelled); left rail: profile sidebar.
- OPEN (owner): *Tutor offers*, pending first, with View Profile, Accept and Decline.
- Matched (owner): one **Successfully matched** card — tutor, avatar, match date (the relationship
  whose `acceptedOfferId` is the accepted offer), the offer message, **Go to My Learning** and
  **View Tutor Profile** — and the full, collapsible **Application History** (declined offers kept).
- Tutor with an ACCEPTED offer: the same card with the learner (public Learner Profile when public)
  and **Go to My Teaching**.
- Smoke (`manual-fixes-smoke.mjs`, live stack): PASS — matched card with date and message, no
  Accept buttons after the match, Application History (1), Go to My Learning focusing the tutor
  with the linked request, View All, Go to My Teaching, tutor mode redirected from `/my-learning`,
  ADMIN redirected from both pages.

## FIX-13 — Learning relationships filtered by the user's side (2026-12-03)

`GET /learning-relationships/mine` returns every match the user is part of, as learner **or** as
tutor. My Learning and My Teaching grouped all of them by `tutorUserId` / `learnerUserId`, so an
account that is tutor in a match saw **itself** as its own tutor on My Learning (reported with a
screenshot: a TUTOR-only account, 17 matches as tutor, listed as "1 tutor · 17 matches" — itself).

- `relationshipsAs(relationships, role, userId)` (`entities/opportunity/model/relationshipView.js`)
  keeps only `learnerUserId === me` for My Learning and `tutorUserId === me` for My Teaching, drops a
  self-match, and returns nothing without a known user (token `sub`).
- Used by the page (cards, Overview counts, details) and the sidebar **Learning relationships**
  card. The request page's match date (`acceptedOfferId`) was not affected.
- Tests: `tests/learning-relationships-role.test.jsx` (both roles on one account, TUTOR-only,
  self-match, no user, sidebar counts).
- Runtime (Wave 0 smoke, LEARNER+TUTOR test account with 2 matches as tutor, 0 as learner): My
  Learning shows the empty state without the user's name; My Teaching shows the 2 learners and
  never the user.

## FIX-23 — Dependent location select (2026-12-04)

- **Source decision.** Marketplace stores `province` / `district` as free text (≤ 100; province
  required for OFFLINE) and has no location catalog. Profile's `GET /locations` is UUID-based,
  pre-2025 shaped (province/district) and seeded locally with one fixture only, so it cannot back
  this form. The FE ships the official catalog in force since 2025-07-01 (Resolution 202/2025/QH15:
  34 provinces/cities, 3,321 wards/communes/special zones; the district level no longer exists)
  in `entities/location/model/vnAdministrativeUnits.json` (source and retrieval date inside),
  loaded as its own chunk (~16 KB gzip).
- **Payload unchanged.** `province` = catalog name without unit type (`Hà Nội`), `district` = the
  ward/commune name with its type (`Phường Cầu Giấy`). The second field is labelled
  *Ward or commune* because that is the level that exists now.
- **UI.** `shared/ui/molecules/SearchableSelect` (ARIA combobox, search with or without diacritics)
  and `entities/location/ui/LocationSelect` (province → its wards; changing the province clears the
  ward; province required only for OFFLINE). Used by Create/Edit Request and the Find Requests
  Location filter (which replaced 7 hard-coded Đà Nẵng district names; `location` + `locationArea`).
- **Older data.** A stored value outside the catalog (`Ha Noi`, `Cầu Giấy`, merged provinces) is
  shown as *Current value* and kept unless the user changes it; its wards are still listed when
  the province matches without diacritics/unit type.
- Verified: unit tests (`location-select.test.jsx`, filter label tests) and a browser check on the
  real Marketplace (legacy value kept on Edit, ward search `cau giay`, reset on province change,
  saved `Đà Nẵng / Phường Hải Châu`, re-edit shows them).
- **BACKEND_CONTRACT_GAP (BE-042, proposed):** no shared location catalog across services
  (Marketplace free text, Profile UUID fixture, Search expects `areaIds`). Proposal: one owner
  publishes the 2025 catalog with stable codes; Marketplace accepts the code alongside the text.
