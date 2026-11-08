# Registration and Learner Dashboard UI preview

## Final flow

Register → Check Your Email → Verify Email → Dashboard (default LEARNER).

Registration keeps email, password, confirmation and the existing terms agreement.
The delayed mock receives only email. There is no mandatory role choice or profile
completion. Verification loading/success/expired/invalid/failed and mock resend
remain intact. Check Your Email displays email once with no email input. Its
collapsed Developer Demo Panel appears only when import.meta.env.DEV is true.
Success offers Go to Dashboard. No auth token or real session is created.

## Optional profile and tutor application

The Learner Dashboard provides Find Tutors, Post Learning Request and Become a
Tutor. Find Tutors and Post Learning Request check learnerProfileCompleted. When
missing, they explain why a profile is needed and offer the existing learner form;
Back to Dashboard cancels without preventing Dashboard access. The continuation
uses an allowlisted action, never an arbitrary return URL. Valid completion saves
sanitized learner text and a shared completion flag, then resumes the selected action. The composer Create
request entry uses the same guard, so it cannot bypass profile completion.

Find Tutors searches existing sample network tutors locally. Post Learning Request
reuses the existing mock CreateTutorRequestModal, validation and quota behavior.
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
- `src/features/auth-verify/ui/VerificationStatus.jsx`: Dashboard continuation.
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

All identity, mail delivery, verification, profile completeness, tutor application,
tutor search and request creation remain mocks. Real integration still needs
verified backend contracts for identity/session, learner profile persistence,
tutor applications/review, tutor discovery and authorization. None of the preview
flags may be treated as server-side identity or permission evidence.
