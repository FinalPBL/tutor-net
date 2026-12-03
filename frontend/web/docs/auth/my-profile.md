> **Shared Request Card V2 (2026-12-04).** Shared heading places icon subject/grade above
> the unmodified user title and request status at top right. Metadata uses a wrapping icon row
> for location/mode, schedule and contract fee; posted date moves to the footer. Secondary button
> outline tokens are neutral, primary Burgundy and 8px radius unchanged. Open is emerald,
> Matched green, Pending amber, Cancelled grey; Backend status mapping and actions unchanged.
> UI-07 and the approved Shared Layout are retained. Safari visual QA remains pending.

> **UI-07 (2026-12-04).** My Learning/Teaching share counterpart presentation, matched-request
> metadata/actions and StatGrid overview. By Request stays default; person grouping/hash links
> remain supported. Tabs have keyboard navigation and linked panels; fallbacks no longer prefix
> the role twice. FE-DATA-01: ProfileSidebar now reads the existing session-keyed useMyOffers
> query/cache directly, rather than optional page arrays. Loading/unavailable never display 0;
> successful empty data does. Layout, relationship grouping, Profile access and Message unchanged.
> Safari visual QA for this checkpoint is pending; UI-04/05/REG-03 desktop were user-approved.

> **UI regressions (2026-12-04).** Sidebar navigation stacks title/subtitle without fixed
> heights or truncation and shares Profile verification colors. Grid slots have explicit
> placement; My Applications constrains its inner grid track and wraps long content/CTAs.
> Safari visual QA is pending after the reported regressions at `9263ca5`.

> **UI-04B (2026-12-04).** RequestHeading/RequestMetadata/RequestFooter presentation
> is shared by Home/Find Requests, My Requests, My Applications, matched requests and details.
> Query hooks, mutation callbacks, permissions and contract formatting stay with their callers.
> Missing fees remain unspecified; request and offer statuses remain separate. Visual QA: NOT VERIFIED.

> **UI-04A (2026-12-04).** Profile and social pages now share PageContainer/Sidebar.
> Rails stick only when they fit below the navbar; tall rails remain in document flow.
> Empty rails are omitted; My Applications uses the existing page scroll restoration hook.
> No API, filtering, pagination or permissions changed. Visual QA: NOT VERIFIED.

> **UI-06 update (2026-12-04).** Profile sections now share `ProfileSection` and
> `ProfileItem` presentation across owner and public pages. Owner sections use compact
> rates, plus Add actions, labelled Edit/Delete icons with native tooltips, and existing
> delete confirmations. Profile buttons use 8px corners and a 40px minimum height;
> Account & Security uses navigation rows. Verification colors follow the API status:
> VERIFIED green, PENDING amber, REJECTED red; unknown values remain neutral.
> Public pages retain their existing data boundary and never offer owner CRUD or
> private certificate file actions. The sidebar sticks only when it fits below the header;
> longer sidebars scroll with the document. API calls, upload, permissions and mutations
> are unchanged. UI-06 was cherry-picked from `0b69c53` onto `integration/fe-social-pr93`,
> preserving the FIX-20 header and role badges. Profile buttons extend shared button tokens;
> ConfirmDialog retains its existing default geometry outside Profile. Vite on port 5173
> serves this worktree. Authenticated visual QA remains **NOT VERIFIED** until inspected
> with real accounts at 390, 768, 1024 and 1440px.

# My Profile and Tutor Application UI preview

> **Status update (2026-11-24, Identity hardening).** This document predates the removal of
> mock authentication. The following statements below are **superseded**:
> - There is no signed-out registration preview, demo login (Demo Learner / Demo Tutor) or
>   simulated email verification. Every page here requires a real Identity session.
> - The local workspace (`tutornet.ui-preview.authenticated-tutor.v1`) belongs to the signed-in
>   session and is cleared on sign-in and sign-out.
> - Approval is never simulated. Nothing local grants or displays the TUTOR role or Tutor Mode;
>   the development review panel offers only *Simulate Rejected*.
>
> See [email-verification.md](email-verification.md#no-mock-authentication).
>
> **Status update (2026-11-25, Learner Profile integration).** Personal information,
> learner details and the avatar now come from the Profile Service
> ([profile-service.md](../integration/profile-service.md)). Superseded below: the local
> `personalProfile`, `learnerProfile` and `learnerProfileCompleted` state, "Save persists
> mock values", the static location list and the sample read-only fallback. My Profile
> also shows the account email (Identity `GET /api/v1/users/me`), *Remove photo* and an
> Education section (add/edit/delete). Phone,
> interested subjects and learning goal are disabled (not in the contract). The local
> workspace (v3) now holds only the tutor application draft.
>
> **Status update (2026-11-29).** *Edit Profile* (now with a pencil icon, right of the name)
> is shown only when the signed-in user's own Profile has loaded (`GET /profiles/me`); while
> it loads or fails, `ProfileStatus` explains why and offers *Try again*. Several forms can be
> open at once (Personal Information, Education); one shared navigation guard keeps every
> unsaved form, and only the first unsaved form asks to discard. See
> [profile-service.md](../integration/profile-service.md#fe-implementation).

> **Status update (2026-12-03, FIX-12).** The local tutor application is **removed**: no draft,
> submit, review panel, "Application Pending", "Continue Tutor Registration" or demo labels remain,
> and the `tutornet.ui-preview.*` keys are cleared. Become a Tutor stays as an honest page (*not
> available yet*, nothing submitted, Apply disabled) until the Backend offers an API (BE-012). Mode:
> Learner mode by default, remembered per account across reloads, Tutor mode only with TUTOR in the
> token. Sections below that describe the application workflow, approval presentation or in-memory
> mode are superseded. See
> [identity-service.md — FIX-12](../integration/identity-service.md#fix-12--authentication--role-ux-2026-12-03).

My Profile is available from the existing Me/avatar navigation and Dashboard. It
composes profile header (name/email/avatar initials/roles/verification), editable
personal information, Learner Profile, Account & Security and Become a Tutor.
Name, optional phone/location/bio have labels, limits and validation. Save persists
mock values; Cancel and route navigation warn before discarding unsaved changes.
No date of birth is added because the existing profile has no such field.
Password/settings buttons explain their deferred backend behavior and never claim
that a password was changed.

## State and identity

The existing onboarding entity and sessionStorage v2 key remain the single source
for personalProfile, learnerProfile, learnerProfileCompleted, tutorDraft,
tutorApplication, submittedAt and rejectionReason. Existing v1/v2 previews hydrate
with safe defaults. New registration clears previous profile/application data.
Preview author IDs are scoped to the registration email so demo authors do
not share a fixed identity. Saved text survives refresh. Actual files, photo data,
object URLs, tokens and sensitive documents are not serialized. Storage failures
fall back to memory; in that environment refresh cannot retain changes.

My Profile, the Dashboard composer and request author derive their preview persona
from the same entity. The existing sample identity is preserved for the existing
real-login path; live profile loading/editing is deliberately not invented.

Learner completion reuses the existing form and validation. Its saved data and
completion flag are shared by My Profile, Find Tutors and Post Learning Request.
An existing completion flag from an older preview remains valid even when the old
preview never stored the field values; the user can edit/add them. No mandatory
registration/profile step is introduced.

## Tutor workflow

NONE → DRAFT → SUBMITTED (Under Review) → APPROVED or REJECTED (demo).
REJECTED → Edit and Resubmit → DRAFT → SUBMITTED.

The existing TutorProfileForm and hook are extended with initial values, a values
callback, application-only basic information, optional qualification/preference
fields and Save Draft/Cancel/Submit actions. Existing TutorProfilePage continues
using its original defaults. Required teaching fields and application name/location
are validated; hourly rate is optional and must be non-negative when present.
An optional collapsed section keeps qualifications/preferences compact on mobile.
No document upload is required. Optional photo upload is local preview-only and is
not saved, even when Save Draft is pressed.

Save Draft stores sanitized text and selections without submitting. Continue
Application from My Profile restores them. Unsaved text/photo changes prompt on
navigation, Cancel or browser unload. Submission has a short mock loading/disabled
state, timestamp, duplicate-submit guard, and confirmation/Under Review screen.
The application details remain viewable. Rejection supplies specific mock feedback
and preserves the draft for editing. Approved shows a demo Tutor Profile and
LEARNER + TUTOR badges. No separate Tutor Dashboard exists, so no dead entry is added.

Review outcome controls are in a development-only Developer Demo Panel; the review
mutation also rejects calls in production. Approval only affects presentation
roles returned by the mock profile selector. The stored base role stays Learner,
no authentication store/token changes, and learner authoring remains available in
Learner mode even when the demo has both badges.

## Files for this task

- `src/entities/onboarding/index.js`: extended centralized state/selectors,
  sanitizers, draft/save/review transitions and account-specific preview identity.
- `src/pages/my-profile/ui/MyProfilePage.jsx`: five profile sections and sample
  read-only fallback for the existing login path.
- `src/features/edit-profile/ui/EditProfileForm.jsx`: personal editing.
- `src/features/edit-profile/ui/LearnerProfileEditor.jsx`: existing learner form
  composition with unsaved navigation handling.
- `src/features/tutor-application/ui/TutorApplicationEditor.jsx`: draft and submit
  orchestration reusing TutorProfileForm.
- `src/shared/model/useUnsavedNavigation.js`: navigation/browser-unload guard.
- `src/features/learner-profile-setup/model/useLearnerProfileForm.js` and
  `ui/LearnerProfileForm.jsx`: optional initial values and change callback.
- `src/features/tutor-profile-setup/model/useTutorProfileForm.js` and
  `ui/TutorProfileForm.jsx`: optional hydration/change/application controls.
- `src/pages/onboarding/ui/OnboardingPages.jsx`: extend the existing Become a Tutor
  workflow with review/status screens and reuse learner editor.
- `src/pages/onboarding/ui/LearnerActionPage.jsx`, `src/pages/home/ui/HomePage.jsx`:
  central mock persona for authoring; no parallel user data.
- `src/features/learner-dashboard/ui/LearnerDashboardActions.jsx`: profile entry
  and correct application CTA across all statuses.
- `src/app/router/index.jsx`: My Profile replaces the placeholder route.
- `tests/onboarding.test.jsx`, `tests/fixtures/email-verification-browser.jsx`:
  model/persistence/review/account-isolation and full UI coverage.

## Verification and limitations

Lint, build and the full Vitest suite are run. The Chrome fixture exercises My
Profile from the avatar, personal Save/Cancel, shared learner completion, security
UI, saved drafts/refresh/continue, required validation, loading, duplicate submit,
unsaved navigation/discard, review feedback/resubmission and approved dual badges
at 390/768/1440 px under Strict Mode. It counts fetch/XHR and checks no auth tokens.
The ordinary suite skips browser tests without CHROME_BIN; the Chrome fixture is
run separately with that variable set.

Everything here remains UI-first. Backend work is needed for profile read/write,
secure account-scoped persistence, photo/document storage, password/account settings,
tutor application validation/review, notifications and actual role authorization.
Personal profile saving is synchronous mock state; submission timing is simulated.
No real application is sent, identity verified or permission granted by these flags.

Final validation: lint/build passed; 357 unit/render tests passed and 9 browser
tests skipped in the default command. The dedicated Chrome fixture passed
separately at all three widths with zero fetch/XHR and no auth tokens. Existing
Node-version and >500 kB bundle warnings remain. Production bundle inspection
confirmed the developer review and verification controls are absent.

## Me dropdown and mode selection

The account-mode feature shares application labels and Tutor eligibility between
Me and My Profile. Drafts show Continue Tutor Registration; submissions show
Application Pending, linking to the existing status view without enabling Tutor
Mode. Existing Tutors have no Become a Tutor card. Approved preview accounts show
Learner Mode / Tutor Mode with a checked active item. Selection updates the preview
dashboard and persists across route navigation in memory, without changing roles,
tokens or application state. Outside click, Escape and responsive styling remain.

BACKEND_CONTRACT_GAP: signed-in getCurrentUser currently returns a static Tutor
sample, not authoritative account roles. That sample is treated as an explicitly labeled Learner demo for account UI;
it cannot establish Tutor eligibility or enable mode switching. Live switching requires an authenticated current-user
role source plus application status and onboarding submission/resume integration.
Backend owners must supply these contracts; no endpoints or fields are invented.
The existing mock onboarding remains isolated to sessions without real login.
Login and token refresh are unchanged. Mode selection is presentation only.

The actual Me menu is `src/widgets/app-header/ui/AppHeader.jsx`, shared by the
Dashboard and profile. It includes My Profile, the shared application label or
Switch Mode group, and Log out. Active mode has a checkmark and primary tint.
Logout clears the existing token store and onboarding preview and opens login.
My Profile badges use the same resolved roles, so the static sample Tutor badge
cannot contradict the learner recruitment card.

Manual verification:
1. Run `npm run dev` in `frontend/web` against the real Identity Service, register, verify
   through the real email link, then sign in.
2. Open Me: My Profile, Become a Tutor, Log out; no Tutor Mode and no demo label. Confirm
   the menu stays below Me at desktop and mobile sizes.
3. Open Become a Tutor and start an application. Return to Me: Continue Tutor
   Registration. Submit the form: Application Pending, without Tutor Mode.
4. In development, the review panel can only simulate rejection; Edit and Resubmit
   reopens the saved draft. Tutor Mode never appears.
5. Open My Profile: LEARNER badge only and the local application status marked (demo).
6. Log out: login opens, tokens and the local workspace are cleared; signing in again
   starts with an empty workspace.

`tests/account-menu-browser.test.js` runs these rendered component interactions
in headless Chrome at 390/768/1440 px, using the real route configuration. Set
CHROME_BIN to the Chrome executable to run it. The authorized-role resolver is
unit tested separately. Live authenticated Tutor verification is blocked by the
missing account-role contract; demo approval never supplies real authorization.

## Application flow audit

Me and My Profile share both application action and status labels. The persisted
`SUBMITTED` state is the existing Under Review state; storage keys and saved draft
shape are unchanged. The resolver also recognizes `UNDER_REVIEW` as a pending
presentation status. Rejected applications open feedback; Edit and Resubmit
reopens the existing form with the saved draft intact. Approved demo profiles
retain a visible Approved (demo) application badge.

Tutor registration adds a teaching profile to the same TutorNET account. It does
not create a second account. Real authorization requires assigned Tutor roles from
trusted authentication. The resolver rejects unknown role sources and exposes
`isAuthorizedTutor` separately from demo presentation switching. Preview switching
requires both a demo Tutor persona and simulated approval.

The Developer Demo Panel remains development-only. Signed-in visits now open the
existing form in explicit Demo Mode, using a separate browser-session sandbox
(`tutornet.ui-preview.authenticated-tutor.v1`). It starts with blank teaching data,
preserves saved drafts across refresh, and never reads real account information.
Me and My Profile show the local demo application status. Simulated approval in
this signed-in sandbox cannot grant Tutor eligibility or enable Tutor Mode. The
review controls only update local state; tokens and real roles stay unchanged.
The anonymous registration preview retains its own storage and behavior. Logout
clears both sandboxes. No demo submission calls a backend API.

BACKEND_CONTRACT_GAP: connect authenticated current-user roles, account-scoped
application status/details, draft save/resume, submit, review feedback and the
post-approval role refresh to the published backend contract when available.
No live fields or endpoints are assumed here. Until then real authenticated
onboarding and real Tutor-mode verification remain blocked; the labeled preview
flow can be exercised independently.

## Tutor application and active mode audit

Registration starts as Learner. Submitting a Tutor application always stores
`SUBMITTED` (Pending/Under Review), including the signed-in Demo Learner account.
Only the existing development review panel can simulate Approved or Rejected.
Rejected applications retain their saved fields for Edit and Resubmit.

Approved preview/demo accounts expose both Learner and Tutor presentation roles.
The active mode is a separate in-memory preference scoped to the same account ID;
switching modes leaves profile data, application status, identity and tokens intact.
Profile badges distinguish the assigned roles from the active mode. Pending,
Rejected and Draft mock accounts cannot activate Tutor even with stale Tutor roles.
The existing Demo Tutor fixture represents an already approved demo account.

Mock accounts and registration previews never set `isAuthorizedTutor`; that flag
requires an authoritative authenticated role source. A signed-in onboarding sandbox
without a mock account shows application status but cannot unlock Tutor mode.
Missing optional Tutor data no longer crashes the profile sidebar.

Backend integration is still required for real registration/verification, application
submission and review, authoritative assigned roles, permission enforcement and
account-scoped durable profile storage. No such API or server authorization is
simulated by this frontend flow.
