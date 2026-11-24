# Registration and Learner Dashboard UI preview

## Final flow

Register → Check Your Email → Verify Email → Sign in → Dashboard (default LEARNER).

## Real Identity integration (Phase 5)

Registration, login, resend, verification, refresh and logout call the real Identity
Service (`src/entities/session/api/sessionApi.js`). The UI-preview onboarding state is
still written for the same-tab demo dashboard, but no authentication step depends on it.

- **Verification link.** Identity mails `<IDENTITY_VERIFICATION_URL>#token=<43-char
  base64url>`. Locally `IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result`.
  `/verify` and `/verify/result` are public routes without the onboarding guard, so a
  link opened in a new tab, another browser or a cleared session works.
- **Outcomes.** Missing or malformed tokens show the invalid state without a request.
  Identity answers `400 INVALID_TOKEN` for unknown, expired and already-used tokens
  alike (and `400 VALIDATION_ERROR` for malformed ones); the UI shows one generic
  "invalid, incomplete, expired or already used" state with *Request a new
  verification email*. `detail` text is never parsed. 429/5xx/network show *Verification
  Failed* with *Try again*. The single-use token is sent once (no refetch on mount,
  focus or reconnect). Success offers *Continue to Sign in*.
- **Resend.** Always calls `POST /api/v1/auth/verification/request`. Without a
  registration email (fresh context) an email field is shown. Success copy does not
  reveal whether the account exists or is verified. After success the button cools
  down 60 s; on 429 it cools down for `Retry-After` seconds (capped at 1 h).
- **Errors.** Mapped from the problem `code` in `src/shared/api/authErrors.js`.
  Login keeps `AUTHENTICATION_FAILED` generic (it also covers unverified accounts).
- **Password.** `src/features/auth-register/model/passwordPolicy.js` mirrors Identity
  `PasswordPolicy`: reject lone surrogates and ISO controls, NFC-normalize, reject
  whitespace-only, ≥ 15 code points, ≤ 72 UTF-8 bytes. The password is sent unchanged.
- **Session.** Refresh uses `POST /api/v1/auth/token/refresh` (the Gateway-public path;
  Identity also accepts `/auth/refresh`). Auth endpoints never trigger refresh and are
  sent without a bearer token. Concurrent 401s share one refresh. A session epoch
  (bumped on login/logout, kept on rotation) stops an older refresh or request from
  restoring a logged-out session or overwriting a newer account's tokens. Logout clears
  locally first and resolves `{ serverRevoked }`.
- **Identity isolation.** A real signed-in account gets `INCOMPLETE_PROFILE_USER`
  (generic name, LEARNER only, not verified) until Profile Service integration.

### No mock authentication

Demo login, demo credentials, simulated verification (`?scenario=`), the Check Email
Developer Demo Panel and the `VITE_ENABLE_AUTH_MOCKS` flag were removed. Registration and
verification never create a preview session: the guest must sign in afterwards. Routes such
as `/`, `/me`, `/learn/*` and `/become-a-tutor` require a real session (`/login` otherwise).
Signed-in users get a local workspace for the not-yet-integrated learner details and tutor
application. It is cleared on sign-in and sign-out, can draft, submit or be rejected
(rejection is a development-only simulation), and never grants or displays the TUTOR role.

### Local setup, contract and Backend gaps

Base URL (`VITE_API_URL`), local setup, business rules, test results and remaining
risks are maintained in [Identity Service integration](../integration/identity-service.md).
Backend issues are tracked in [BACKEND_ISSUES.md](../BACKEND_ISSUES.md).

## Optional profile and tutor application

The Learner Dashboard provides Find Tutors, Post Learning Request and Become a
Tutor. Find Tutors and Post Learning Request check learnerProfileCompleted. When
missing, they explain why a profile is needed and offer the existing learner form;
Back to Dashboard cancels without preventing Dashboard access. The continuation
uses an allowlisted action, never an arbitrary return URL. Valid completion saves
sanitized learner text and a shared completion flag, then resumes the selected action. The composer Create
request entry uses the same guard, so it cannot bypass profile completion.

Find Tutors searches existing sample network tutors locally. Post Learning Request
reuses the existing mock CreateTutorRequestModal and validation. No fixed quota is enforced while the SRS BR-12 entitlement policy remains undefined.
Requests remain local. The ordinary authenticated Home and Login/API client are
unchanged; other protected routes retain their original authentication behavior.

Become a Tutor is a separate route. Opening it does not change role or application
state. Start tutor application creates a DRAFT. The existing TutorProfileForm must
pass validation before submission changes the application to SUBMITTED. The UI
labels it awaiting review (simulation), never approved. The stored base role remains LEARNER at all stages. Approved adds a demo Tutor badge alongside Learner, without real permissions. See [My Profile and Tutor Application](my-profile.md) for the expanded workflow.

## Preview persistence and migration

`entities/onboarding/index.js` owns the observable sessionStorage state under
`tutornet.ui-preview.onboarding.v2`:

- version: 2
- email
- status: REGISTERED_UNVERIFIED or EMAIL_VERIFIED
- role: ROLES.LEARNER (the existing internal constant is `learner`)
- learnerProfileCompleted: boolean
- tutorApplication: NONE, DRAFT, SUBMITTED, APPROVED or REJECTED (review outcomes are development-only simulations)

No passwords, tokens or photos are persisted. Personal/learner text and tutor application drafts are stored in the same preview state. Refresh resumes the
verified Dashboard and completion/application flags. Unsaved form values reset after refresh; saved tutor drafts and learner details are retained. Unavailable storage uses an in-memory fallback. Malformed
state is rejected. This is UI flow control, not a frontend security guarantee.

Legacy v1 state migrates once: REGISTERED_UNVERIFIED stays unverified; EMAIL_VERIFIED,
ROLE_SELECTED and PROFILE_COMPLETED become verified default Learners. Legacy role
and profile completion grant neither Tutor status nor profile completeness. The
old key is removed. New registration/Exit preview also clear legacy state. The old
/onboarding/role and /onboarding/profile URLs are compatibility redirects to
Dashboard after the verification guard; mandatory role/profile logic is removed.
The unused ChooseRoleForm is deleted; existing profile forms/pages are retained.

## Files changed for the final flow

- `src/entities/onboarding/index.js`: v2 state, migration and optional transitions.
- `src/features/auth-verify/ui/VerificationStatus.jsx`: result states (Sign in continuation in real mode).
- `src/features/learner-dashboard/ui/LearnerDashboardActions.jsx`: action entries.
- `src/features/tutor-profile-setup/ui/TutorProfileForm.jsx`: optional primary label
  for application submission; existing profile page behavior is preserved.
- `src/features/choose-role/ui/ChooseRoleForm.jsx`: removed unused role selector.
- `src/pages/onboarding/ui/OnboardingPages.jsx`: guards, learner completion, and
  separate tutor application using existing forms.
- `src/pages/onboarding/ui/LearnerActionPage.jsx`: completion prompt, sample tutor
  search, and existing request modal.
- `src/pages/home/ui/HomeEntry.jsx`, `HomePage.jsx`: verified default Learner entry.
- `src/widgets/home-feed/ui/HomeFeed.jsx`, `Composer.jsx`: optional preview user
  and request interception; normal user behavior unchanged.
- `src/app/router/index.jsx`, `src/shared/config/routes.js`: final routes/aliases.
- `tests/onboarding.test.jsx`, `tests/email-verification.test.jsx`,
  `tests/email-verification-browser.test.js`, and its fixture: final-flow coverage.

## Validation and limitations

Run lint, build and Vitest from frontend/web. Unit tests cover default Learner,
verification ordering, independent profile/application flags, migration of every
v1 step (including legacy Tutor), malformed storage and refresh rehydration.
Chrome tests exercise Register → Verify → Dashboard, profile prompts from both
entries, composer interception, cancellation, required-field validation, request
resumption, sample tutors, tutor draft/submission, refresh/remount, old URL aliases
and responsive layouts at 390/768/1440 px in Strict Mode with zero fetch/XHR calls.
The Chrome fixture requires CHROME_BIN; the default suite skips browser tests.

Registration, mail delivery, verification and sessions use the real Identity Service
(see above). Profile completeness, tutor application, tutor search and request
creation remain mocks. Real integration still needs
verified backend contracts for identity/session, learner profile persistence,
tutor applications/review, tutor discovery and authorization. None of the preview
flags may be treated as server-side identity or permission evidence.
