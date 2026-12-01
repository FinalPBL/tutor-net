# Profile Service — FE integration

Status as of 2026-11-30 · scope: **Learner Profile** and **Tutor Profile** (becoming a tutor is still blocked by [BE-012]).

**Learner Profile is integrated (local, through the local edge).** Personal information,
learner details, avatar (upload and *Remove photo*), educations (add, edit, delete) and
locations use the real Profile Service; the account email comes from Identity
`GET /api/v1/users/me`. There is no mock and no local fallback.

## Contract references

| Topic | Source |
|---|---|
| OpenAPI | `services/profile-service/docs/openapi.json` (v0.2.0) |
| Identity and Kafka contract | `services/profile-service/docs/profile/integration-contract.proposal.md` |
| Cross-service proof | `integration-tests/identity-profile-e2e` (A04) |

## Base URL

The same `VITE_API_URL` and shared Axios client as Identity. Locally, `VITE_API_URL` points
at the local edge, which routes `/api/v1/profiles/**`, `/locations`, `/learners` and
`/tutors/{id}` to Profile. See [local-environment.md](local-environment.md).

## Business rules that matter for Learner Profile

- **Provisioning:** Identity publishes `identity.user.created` at registration. Profile then
  creates a row with `onboardingStatus=PENDING`, `fullName=null` and no learner extension.
  Until that row exists, `GET /profiles/me` returns 409 `PROFILE_NOT_READY`.
- **Auth:** a Bearer JWT from Identity (issuer, JWKS, audience `tutornet-api`). Roles come
  from the Identity access-context, not from the token the client sends. A new account is
  `LEARNER`.
- **Writes:**
  - `PATCH /profiles/me` takes `application/merge-patch+json` with `fullName` (1–150),
    `bio`, `locationId` (UUID from `/locations`) and `learner.currentGrade` (≤ 50).
  - Writing `learner` requires the LEARNER role; writing `tutor` requires TUTOR.
- **Errors:** Problem Details, mapped by `code`, for example `PROFILE_NOT_READY`,
  `FORBIDDEN`, `VALIDATION_FAILED` and `DEPENDENCY_UNAVAILABLE`.

## FE implementation

| Concern | Where | Behaviour |
|---|---|---|
| API client | `src/entities/profile/api/profileApi.js` | Shared Axios client + `VITE_API_URL`. `GET/PATCH /profiles/me` (merge patch), `GET /locations`, `PUT/DELETE /profiles/me/avatar`, avatar link, educations CRUD. Every call takes an `AbortSignal`. |
| Queries | `src/entities/profile/model/profileQueries.js` | TanStack Query on the app's single client (`src/shared/api/queryClient.js`). Keys `['profile', <userId>, …]`; the user ID is the access-token `sub` (cache scope only, never authorization). |
| Session isolation | `bindProfileSession` (bound in `QueryProvider`) | On sign-in, sign-out or an account switch in another tab: in-flight Profile requests are aborted and every `['profile', …]` entry is removed. A mutation that finishes after a session change does not write to the cache. A token refresh for the same user keeps the cache. |
| Provisioning | `profileRetry` | `409 PROFILE_NOT_READY` is retried every 1.5 s for ~30 s with a "Setting up your profile…" state; other 4xx are not retried; network/5xx once. |
| Errors | `src/entities/profile/model/profileErrors.js` | Mapped by `code` (`VALIDATION_FAILED` with `fieldErrors`, `FORBIDDEN`, `RESOURCE_NOT_FOUND`, `FILE_TOO_LARGE`, `UNSUPPORTED_MEDIA_TYPE`, `STORAGE_UNAVAILABLE`, `DEPENDENCY_UNAVAILABLE`, network). `ProfileStatus` shows loading, provisioning and error + *Try again*. A `403 FORBIDDEN` whose `fieldErrors[].field` is `learner` or `tutor` (Profile Service "Role required", raised before anything is written) says that section needs that role and that nothing was saved; any other 403 keeps the generic message (no cause is guessed). |
| Locations | `listAllLocations` (`profileApi.js`), `useLocations` | `GET /locations?page=N&size=100` while `hasNext` is true (Backend size 1–100). Ids are de-duplicated; an empty page ends the list; more than 50 pages fails the list (no endless requests). A failure on any page fails the whole list, so a partial list is never offered. |
| Unsaved changes | `src/shared/model/useUnsavedNavigation.js` + `unsavedRegistry.js` | React Router consults one blocker at a time, so every form registers in one registry and the first registered form renders the single `useBlocker` guard. Navigation is blocked while any form is unsaved; only the first unsaved form asks to discard. Saving, cancelling or failing one form never affects another. Used by Personal Information, Education, the Learner completion form and the tutor draft. |
| Avatar | `useAvatarImage` | `avatarUrl` is an authenticated API path that returns `{ url, expiresAt }` ([BE-018]). The link is refreshed 30 s before the Backend's `expiresAt` (60 s if absent), and on window focus once expired. If the image fails to load (expired while the tab slept, revoked, storage unreachable) a fresh link is fetched once; if that fails too, initials are shown. A successful load resets the retry. No storage host is configured or assumed; only `/api/v1/profiles/<uuid>/avatar` paths are followed and only http(s) links are rendered. |
| UI | My Profile (email, *Remove photo*, Education section), Personal Information form, Learner completion page, Profile sidebar, Learner dashboard card, Find Tutors / Post Learning Request gating | Same layout and components; data from `useMyProfile()`. The local workspace (`entities/onboarding`) now holds only the tutor application draft (v3; v2 learner data is ignored and cleared). |

### Field mapping

| UI field | Contract | Note |
|---|---|---|
| Full name | `fullName` (1–150 code points) | Same limit as the contract (was a 100-character UI limit). |
| About me | `bio` | Empty → `null`. |
| Location (personal and learner) | `locationId` from `GET /locations` | One value on the Backend; both forms edit it. Option label: `district, province`. |
| Current grade or level | `learner.currentGrade` (≤ 50) | The readable grade name (`Grade 9`, `University`) is stored. |
| Profile photo | `PUT /profiles/me/avatar` (JPEG/PNG ≤ 5 MB) | Uploaded after the learner details are saved; a failed upload keeps the details and shows the error, and the photo stays selected (still unsaved). After a fully successful save the form is reset from the saved Profile, so the uploaded photo no longer counts as unsaved. |
| Phone, Interested subjects, Learning goal | — | Not in the contract ([BE-013]): rendered **disabled** with "Not supported yet — this field is not saved." Nothing is stored locally. |

### Validation rules

Source: OpenAPI v0.2.0 and the Backend validators (`CommandParser`, `MergePatch`, `Fields`,
`Values.YearRange`, `FileValidation`); every boundary was confirmed live on 2026-11-25.
Text is trimmed and counted in Unicode code points (as on the Backend); blank optional text is
sent as `null` (the Backend rejects `"  "`). Errors are shown inline under the field
(`aria-invalid`, red border, message) plus a form-level alert, as in the Register form; after
the first submit they follow the input. Backend `fieldErrors` are shown on the same fields.

| Field | Rule (FE = Backend) | Source |
|---|---|---|
| Full name | required, 1–150 | contract |
| About me | optional, ≤ 500 | **existing UI limit**; contract has none ([BE-020]) |
| Location | optional (personal and learner form); must be an ID from `GET /locations` | contract: UUID or null |
| Current grade | required in the learner form (a completion field); one of the grade list (all ≤ 50) | contract: ≤ 50 or null |
| Institution | required, 1–255 | contract |
| Degree / Field of study | optional, ≤ 150 / ≤ 255 | contract |
| Start / End year | optional, whole number 1–9999, end ≥ start; unparsable browser input is an error (never a silent null) | contract; 1 → 5 is accepted ([BE-020]) |
| Description | optional, no limit | contract has none ([BE-020]) |
| Avatar | JPEG/PNG, 1 B–5 MiB, file signature must match its type, decodable, ≤ 25 megapixels; the form waits while the check runs | `FileValidation` |

### Educations

My Profile → *Education* (learner mode): list from `GET /profiles/me/educations`, *Add
education*, *Edit* (merge patch with the full representation; emptied optional fields are
sent as `null`) and *Delete* (confirmation). Fields: school or institution (required, ≤ 255),
degree (≤ 150), field of study (≤ 255), start/end year (1–9999, end ≥ start), description
(no limit: none in the contract, [BE-020]). Same validation as the contract before any request;
Backend `fieldErrors` are shown on failure. Mutations invalidate the list and the profile.

### Account email

`GET /api/v1/users/me` (Identity API-11; `/api/v1/auth/me` returns the same body) →
`{ userId, email, roles }`. The email is shown only when `userId` matches the current
session; it is cached under the same user-scoped Profile key and cleared with it. Not a
contract gap. The Gateway route is configured on `dev` but not verified at runtime ([BE-019]).

### Profile completion

Two Backend states, verified live on 2026-11-25 (one account, step by step):

| Step | `onboardingStatus` | `learner` |
|---|---|---|
| Provisioned | `PENDING` | `null` |
| `fullName` set | `COMPLETED` | `null` |
| + `currentGrade` | `COMPLETED` | `{ visibility: PUBLIC, missingFields: [] }` |
| `currentGrade` cleared | `COMPLETED` | `{ visibility: HIDDEN, missingFields: ["currentGrade"] }` |

- `onboardingStatus` is account-level onboarding (valid `fullName` only). It is **not shown**
  as profile completion (the former "Profile completed/pending" header badge was removed: it
  could say "completed" while the learner profile was incomplete).
- Learner completion is the only completion shown, from `learner.missingFields` and
  `learner.visibility`. When `learner` is `null` the same two required details (full name,
  current grade) are checked on the returned data and the profile counts as not visible.
- Display (same text everywhere: My Profile, Home sidebar, Learner dashboard card, Find
  Tutors / Post Learning Request gate, learner form notice):
  - status: "Complete — visible to tutors" (PUBLIC), "Complete — not visible to tutors yet"
    (no missing field but HIDDEN), or "Incomplete — add: <missing details>";
  - "N of M required details" instead of a percentage (the Backend has none);
  - My Profile lists each required detail as *added* or *missing*;
  - a required detail the UI does not know yet is listed by its Backend name.
- Full name is edited in My Profile; if it is the only missing detail, the Find Tutors /
  Post Learning Request gate links there ("Add your full name").
- UI state only: it never grants roles or permissions.

**Learner form vs contract:** current grade is required (a completion field). Location is
**optional** (it was required by the earlier UI, but the contract and completion do not need
it). No BE-020 business rule is applied before the Backend agrees on it.

### Tutor (integrated 2026-11-30)

Shown on My Profile when the Identity token carries `TUTOR` (account mode follows the token
roles only; a LEARNER-only account never sees tutor mode). Everything is read from
`GET /profiles/me` → `tutor` and refetched after each change; nothing is stored locally.

| Feature | API | FE |
|---|---|---|
| Create tutor extension / teaching details | `PATCH /profiles/me` `{ tutor: { experienceYears, teachingMode } }` (FE "Hybrid" = `BOTH`) | `features/edit-tutor-profile` `TeachingDetailsSection` |
| Teaching areas | `PUT /profiles/me/tutor/teaching-areas` `{ locationIds }` (Online clears them) | same form, chips from `GET /locations` |
| Rates | `PUT`/`DELETE /profiles/me/tutor/rates/{HOUR\|SESSION\|MONTH}` `{ amount }` (VND) | `RatesSection`; sidebar shows the hourly (else first) rate |
| Experiences | `POST`/`PATCH`(merge)/`DELETE /profiles/me/tutor/experiences[/{id}]` | `ExperienceSection` |
| Certificates | `POST` multipart (`metadata` JSON text + `file`), `PATCH` metadata, `PUT …/{id}/file`, `DELETE`; file via `GET /api/v1/tutors/{id}/certificates/{cid}/file` → signed URL | `CertificatesSection` (PDF/JPG/PNG ≤ 10 MB, checked before upload) |
| Verification | status from `tutor.verificationStatus`; `POST /profiles/me/tutor/verification-requests` only when `REJECTED` (409 `INVALID_STATE` otherwise) | `VerificationCard` (+ visibility and missing fields) |
| Subjects × grades | Skill `GET /api/v1/tutors/{id}/capabilities`, `PUT /teaching-pairs` | `TeachingCapabilitySection` (every chosen subject × every chosen grade) |
| Public tutor profile | `GET /api/v1/tutors/{id}` (404 until visibility `PUBLIC`: full name + years + mode) | `/tutors/:userId`; linked from offers and learning relationships |

Backend rules surfaced in the UI: every tutor change puts verification back to `PENDING`;
`TUTOR_NOT_READY` (409) before the extension exists. Not offered (no contract field,
[BE-013]): headline, achievements, availability, named skills (`/skills` catalog empty).

Still MOCK / blocked: "Become a Tutor" application (local draft, [BE-012] — no self-service
TUTOR role, re-checked 2026-11-30 on `origin/dev`); the unlinked `/tutor-profile` onboarding
form. The admin decision endpoint is not exposed by the local edge (admin UI out of scope).
Gateway (`workload.yaml`) routes every tutor path used here, including
`POST /profiles/me/tutor/certificates/{id}/verification-requests` (implemented in
`AdminCertificateController`; an earlier note here wrongly said it was missing). A REJECTED
certificate shows *Request review again* (integrated 2026-11-30, browser smoke PASS after an
admin rejection via the API).

Smoke (2026-11-30): `e2e/selenium/smoke/tutor-profile-smoke.mjs` PASS (name, teaching details,
area, Skill pairs, session rate, experience add/delete, certificate upload/open/delete,
verification pending + public, public profile); `tutor-verification-smoke.mjs` PASS (admin
REJECTED via API → *Request verification again* → pending). API: another account reads the
public profile and capability (200).

## FIX-11 — avatar "disappears" after returning to the site (2026-12-02)

Investigated on the live local stack; no Frontend or contract change was needed.

| Check | Result |
|---|---|
| Fresh sign-in, reload | Navbar and sidebar photo load (`GET /profiles/{id}/avatar` 200 → signed S3 link 200) |
| Tab left 11 min (access token 600 s and signed link 300 s both expired), then back | Link request 401 → `/auth/token/refresh` 200 → new link 200 → photo loaded; in-app navigation keeps it |
| Website reopened after expiry (full load) | Photo loaded |
| Profile DB vs S3 | 39 `avatar_object_key` values, all objects present (1 orphan object) |

**Actual causes found:**
1. **The browser smoke overwrote the learner's real photo.** `e2e/selenium/smoke/manual-fixes-smoke.mjs`
   uploaded a 1×1 red PNG to the learner account that is also used for manual testing, on every run.
   Profile keeps only the current object (the previous one is deleted), so the original photo cannot
   be recovered from storage; the account showed a plain red circle. The smoke now backs the
   learner's photo up through the Profile API and restores it at the end (or deletes the test photo
   if there was none). Restore ran (`PUT /profiles/me/avatar` 200, same bytes afterwards), but the
   account's photo was already the test image, so restoring a different real photo is not yet proven.
2. **Lightweight local stack (2026-12-02):** Profile was started with `OUTBOX_ENABLED=false`, and every
   photo change failed with 500 (`ConfigurationException: Profile event publication is required but
   disabled`, `AvatarService.avatar` → `NoopEventJournal`). The launcher now keeps the outbox on for
   Profile, Skill, Marketplace and Social Content.

Not covered: Safari (no automated run). The expiry/refresh path above was exercised in Chrome only.

## Test results (2026-11-29, review fixes)

Fixes: several open forms lost unsaved changes (one router blocker per form; only the last
one was consulted); an uploaded photo still counted as unsaved after a successful save; the
location list stopped at the first page of 100; the 403 role answer used a generic message;
*Edit Profile* has a pencil icon. Run on `integration/fe-be-v2` after merging `origin/dev`
`ed598a9`, with uncommitted FE changes.

| Check | Result |
|---|---|
| `npx eslint .` / `npx vite build` | PASS / PASS |
| Vitest with `CHROME_BIN` (`npx vitest run`) | 809 passed, 2 failed: `post-header-layout` (Find Requests toolbar) and `sidebar-navigation-browser`, the known baseline failures above; both also fail when run alone and do not use the changed modules |
| `tests/profile-form-state.test.jsx` (new, 21 tests) | Registry: two open forms, save one / both, cancel one, allowed navigation, change notifications. Locations: 0, 1, 100, 101, 250 records (1, 1, 1, 2, 3 requests), failure on a later page, duplicates, empty page with `hasNext`, page limit (default 50), malformed page. 403: `learner` / `tutor` role message, generic 403 without a section field, section field on 422, no retry |
| `tests/profile-forms-browser.test.js` (new, headless Chrome at 390 / 768 / 1440 px) | Edit Profile visible with a 16 px pencil, inside the viewport, ≥ 44 px tall, right of the name from 768 px, no horizontal overflow; hidden while the Profile fails to load. Two forms open: a clean later form no longer releases a dirty one; Keep editing / Discard; cancel one form; save Education while Personal Information stays guarded; PATCH 422 keeps value and guard; successful save frees navigation. Remove photo: 503 failure then success. Learner completion: upload success (no prompt), upload failure (still unsaved), replace, 403 without upload. Fails against the previous hook (navigation not blocked) and without the avatar fix (photo still pending) |
| Selenium `npm run test:e2e` | **Not run**: Identity, Profile and the local edge were not running (`curl` to :8081 / :8083 / :8090 failed) |

## Test results (2026-11-25)

### FE (this integration)

| Check | Result |
|---|---|
| `npx eslint .` / `npx vite build` | PASS / PASS |
| Vitest (`npx vitest run`) | 733 passed, 2 failed (pre-existing baseline: `filter-presentation`, `opportunity-regressions`), 10 browser tests skipped without `CHROME_BIN` |
| Browser tests (`CHROME_BIN` set) | 8/10 passed; `post-header-layout` (Find Requests toolbar) and `sidebar-navigation-browser` fail at baseline `34b44ee` too |
| `tests/profile-integration.test.jsx` | 39 tests: API, contract mapping, errors, provisioning, avatar refresh, session isolation, pages without fallback |
| `tests/profile-validation.test.jsx` | 75 tests: EP/BVA for every field above (code points, emoji, years 0/1/2/9998/9999/10000, decimals, exponent, badInput, end < start, avatar 0 B / 5 MiB / 5 MiB + 1, signature mismatch, undecodable, 25 MP / 25 MP + 1), inline-error rendering, surrogate-safe initials |
| `tests/profile-completion.test.jsx` | 7 completion states (provisioned, name only, grade only, complete, grade cleared, complete hidden, unknown field): My Profile, sidebar and Dashboard show the same status and `N of 2 required details`, no onboarding badge or percentage |
| Selenium `05-profile` focused (real Identity + Kafka + Profile + S3) | **17/17 PASS** (`RUN-20261124-195549`, includes PRO-017 completion consistency) |
| Selenium full regression (Identity 54 + Profile 16, before PRO-017) | **70/70 PASS** (`RUN-20261124-193542`), on a frozen snapshot (tree hash `37398412…` identical before and after the run), started after the Identity rate-limit window reset |

Selenium Profile cases: PRO-001 provisioning · 002 personal update + reload · 003 client
validation · 004 learner + avatar upload · 005 invalid image blocked in the FE, Backend 422 via
the shared client · 006 same-tab isolation (counts only HTTP 200, records cancelled requests,
checks account B's data) · 007 educations/avatar through the shared client · 008 tutor 403 ·
009 Profile unreachable → error + retry · 010 Education CRUD via UI · 011 Remove photo ·
012 avatar link failure → fresh link → initials · 013 email and isolation · 014 **Education
year BVA** (0, 10000, "1e", end < start rejected inline without POST; 1–5 and 9999–9999 stored) ·
015 **name/bio BVA** (151 rejected, 150 emoji stored and reloaded, 501 bio rejected, blank bio →
null) · 016 **avatar checks** (empty file, PNG named .jpg rejected; valid PNG uploaded once). · 017 **completion consistency** (name only → `1 of 2 required details` / `Incomplete — add: Current grade` on My Profile and Home; Location optional; after grade → `Complete — visible to tutors`, BE `missingFields: []`, `visibility: PUBLIC`).

Findings fixed in this round: the FE name limit (100) was stricter than the contract (150);
lengths were counted in UTF-16 units instead of code points; non-numeric year input was saved
as an empty year; a self-imposed 1000-character description limit; avatar files with a wrong
signature or undecodable content were only rejected by the Backend; a photo chosen just before
*Finish setup* could be skipped while being checked; initials split emoji into half a
surrogate pair (shown as "?").

### Environment (2026-11-24)


| Check | Result |
|---|---|
| Profile `mvn verify` | **BUILD SUCCESS**: 237 unit, 43 integration, 0 failures |
| New user: register 201 → confirm 204 → login 200 → `GET /profiles/me` | **200**, same `userId`, `PENDING`, provisioned in ≈8 s |
| Kafka `identity.user-events.v1` | 1 × `identity.user.created` (producer `identity-service`, key = userId); consumer lag 0 |
| `GET /profiles/me` with no token or a bad token | 401 / 401 |
| Account registered before provisioning was on | 409 `PROFILE_NOT_READY` ([BE-010]) |
| Edge denies `/internal`, `/api/v1/admin`, `/actuator`, Skill and Marketplace paths | 404 |

The build ran from a clean `git archive` copy with `-Dc05.identity.jar` set, because a
VS Code Java extension was writing to the workspace `target/`.

## Remaining risks

- [BE-010]: existing accounts have no profile.
- [BE-013]: fields missing from the contract (`phone`, `learningGoal`, `interestedSubjects`).
- [BE-015]: the MinIO image is unavailable, so local storage uses A04's S3-compatible image.
- [BE-016]: only one fixture location is seeded.
- [BE-018]: avatar links are signed URLs on the storage host; that host must be reachable
  from the browser in every environment.
- Becoming a tutor is blocked by [BE-012]; tutor accounts (role granted by an ADMIN) are fully supported.
- [BE-020]: the contract accepts unrealistic education years (1–9999, e.g. 1 → 5) and
  unbounded `bio` / `description`.
- [BE-019]: Gateway routes for `/api/v1/users/me` and the Profile paths are configured on
  `dev` (`infrastructure/kubernetes/ops2/gateway/workload.yaml`); no request has gone through a
  running Gateway yet (runtime verification pending).
- FE: *Remove photo* is on My Profile; uploading a new photo stays on the Learner
  completion page (existing design).

## Manual check

1. Run the local environment ([local-environment.md](local-environment.md)) and
   `VITE_API_URL=http://localhost:8090 npx vite`.
2. Register, verify through Mailpit and sign in. My Profile shows "Incomplete — add: Full
   name, Current grade · 0 of 2 required details" (no "Profile completed/pending" badge).
3. Edit Profile: phone is disabled; set name, location (Fixture District) and About me →
   *Profile updated.* Reload: values persist. The Learner Profile card shows
   "Incomplete — add: Current grade · 1 of 2 required details" (no "Profile completed").
4. Complete Learner Profile: subjects and learning goal are disabled; choose a grade,
   location (optional) and a PNG → My Profile shows "Complete — visible to tutors · 2 of 2
   required details" and the photo; Home sidebar and dashboard show the same.
5. My Profile: your email is shown; *Remove photo* → confirm → initials. *Education* → add,
   edit, delete; reload after each step.
6. Log out, sign in with another account in the same tab: nothing of the first account
   (name, email, education, photo) is shown.

[BE-010]: ../BACKEND_ISSUES.md#be-010
[BE-012]: ../BACKEND_ISSUES.md#be-012
[BE-013]: ../BACKEND_ISSUES.md#be-013
[BE-015]: ../BACKEND_ISSUES.md#be-015
[BE-016]: ../BACKEND_ISSUES.md#be-016
[BE-018]: ../BACKEND_ISSUES.md#be-018
[BE-019]: ../BACKEND_ISSUES.md#be-019
[BE-020]: ../BACKEND_ISSUES.md#be-020
