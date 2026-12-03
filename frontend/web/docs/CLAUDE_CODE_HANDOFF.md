# Claude Code handoff — TutorNET Web after UI-10

## UI-REG-09 — Profile consistency (latest)

- Source checkpoint: **`260c64494e649fa8ea72115c1d17222c0dc5fc63`**, from clean `c04640c8` on `integration/fe-social-pr93`.
  Later changes through FIX-31/UI-REG-08 are preserved; do not restore the older UI-10 checkpoint.
- Shared ProfilePageShell now has one centered column bounded at 1000px for Learner/Tutor My Profile,
  Public Profile and its existing Become a Tutor consumer. All sections share width and spacing.
- Tutor verification/visibility, missing-field guidance and rejected-only verification resubmission
  move into ProfileHero using the existing feature. Learner visibility is shown from the actual response
  in the header; no status, contract or permissions are inferred/changed.
- Removed My Learners and Account & Security side cards. My Teaching remains on Navbar; shared header
  Account options opens the existing Account Settings and Change Password dialogs. Workspace edit/settings
  navigation, Edit Profile, uploads and all section CRUD are retained. Become a Tutor remains in the main flow.
- ProfileHero no longer clips its action menu; its cover retains rounded top corners. Public profiles remain
  read-only and have no private account actions. Other shared sidebar layouts are unchanged.
- **VERIFIED:** 55 targeted unit/render tests across Tutor Profile, Learner completion, Profile links and
  form state, plus one Chrome browser test (56 distinct). Chrome checks four Profile variants at
  390/768/1024/1440/1920px: centered/max-width column, aligned sections, no horizontal overflow/sidebar,
  reachable settings/password menu and no public management actions. Related lint/diff checks pass.
- **NOT VERIFIED:** Safari runtime/visual acceptance. The read-only Safari automation check did not respond
  and was stopped; Safari settings/services were not changed. Chrome component checks are not live CRUD E2E.
- No production build requested/run in this UI-only pass. Earlier build evidence remains historical.
  No Backend changes, mock app data, service startup, push, merge or integration work.

Date: 2026-12-04. UI work is stopped. This document does not authorize this agent to begin FE–BE integration.

## Source of truth

- Worktree `/Users/minhthu/Documents/tutor-net-fe-social`, branch `integration/fe-social-pr93`.
- UI-10A refined source/test commit **`b847b11f3d0ef3699931951807d9cfb2d3322997`**, continuing clean `413d7dfd`. Workspace actions from `485df109` are preserved; no separate UI-10B changes were present. Subsequent commit updates handoff docs only.
- Previous UI-09 source/test commit **`b995aeaaec2495054acd44022447659df1056b1d`**; the subsequent freeze commit changes docs only.
- Check current HEAD and working tree before any future action. Never discard another contributor's work.
- `integration/fe-be-v2` is the eventual delivery branch, still at `0b69c53`. Do not develop from its
  older UI or move/reapply the source blindly. No push/merge/rebase/cherry-pick is performed by this handoff.
- [UI_FREEZE.md](UI_FREEZE.md) records all UI checkpoints and the verified/unverified scope.

Read-only preflight from the repository root:

```sh
pwd
git branch --show-current
git status --short
git log -4 --oneline
git diff 260c6449 HEAD -- frontend/web/src frontend/web/tests frontend/web/package.json frontend/web/package-lock.json
```

For the docs-only handoff HEAD the last command is empty. If it is not, inspect those changes;
never reset/restore/clean/stash someone else's work to force the checkpoint.

## What is frozen

- UI-00–10, Request Card V2, FE-DATA-01 and UI-REG-01–03 are preserved.
- Shared two/three-column outer frame/left rail alignment approved at `45cd7eb8` is retained.
  UI-10A keeps full-height transparent rails with natural-height white cards; default Profile Sidebar and Messaging remain specialized.
- Desktop >=1024px: equal available-height rails and center-only scrolling when both rails fit.
  An oversized rail switches to document scrolling so all content is reachable. Mobile/tablet
  use document flow. Profile and Workspace share one card with a divider; footer follows it
  immediately outside the card. Right-side cards stay compact; no empty right rail or artificial widgets.
- Shared scroll restoration now follows the active main/document scroll owner (FIX-21).
  Preserve the sticky toolbar's main-local zero offset and the measured Navbar height.
- ProfileHero/ProfileRoleBadges preserve FIX-20; public profile actions/data remain contract-limited.
- The right-side Application Summary uses the same session-keyed useMyOffers cache as My Applications.
  Loading/unavailable are not 0; only successful empty data is 0.
- Workspace actions are compact rows with icons, hover, keyboard focus and chevrons. The shared
  Card uses its normal surface; no sidebar-wide Card context remains.
- Shared Quick Links is removed; Navbar owns page navigation. Workspace offers real Profile/edit/
  settings actions; Learner Create Request uses the existing guarded/completion-checked flow.
  Both Profile modes consume navigation state to open their existing editor/settings without layout
  changes. No saved-list route exists, so Saved Posts is omitted. Complete Learners hide the extra
  completion block. Left Listed Rate is removed; contextual right-side widgets remain.
- Learner completion does not infer completeness from onboardingStatus or fabricate a percentage.
- MessageButton, matched request grouping, accepted-offer resolution, REST send ids/retries,
  Firebase subscriptions, polling, optimistic updates and session cleanup are unchanged.
- Notifications mark-one/read-all behavior and the post owner's deletion confirmation remain intact.
- Post image full view uses the already displayed signed URL; there is no new storage host or upload flow.

## Next phase boundary

Claude Code owns the separately assigned FE–BE integration stage. Start only with that stage's
explicit instructions, scope and deployment permissions. This freeze does not authorize service
activation, test-data API writes, Firebase setup, Backend changes, merging or publishing.

Before integration, obtain/confirm UI-09 and UI-10 Safari acceptance. Then plan small service-specific checks
against the current contract and runtime, preserving all FIX-01–22. Never enable optional Backend
capabilities by assumption or change API responses for presentation convenience.

## Evidence to carry forward

- User approved desktop Safari through `2223078f` within the then-running services.
- UI-10A Safari feedback refinement: 61 distinct targeted tests passed (60 unit/render + 1 Chrome
  browser test); related lint/diff checks clean. Both roles, five widths, natural card/footer geometry,
  fixed rails/feed scroll and long-sidebar fallback verified in isolated Chrome. No new build requested
  or run for this feedback pass; the prior production build below belongs to `485df109`.
- Previous UI-10 navigation: 54 distinct targeted tests passed (53 unit/render + 1 Chrome browser test; initial panels had 97 targeted tests), lint and
  diff whitespace checks clean. Both-role Workspace actions and five-width panel heights/footer/overflow fallback and same-viewport
  route alignment checked; desktop scroll restoration checked with an explicit browser scroll event.
  Final UI-10 production build passed with the existing Node/chunk warnings; no new service started. Vite 5173 remains in the source worktree.
- UI-09: 213 distinct targeted automated tests passed (210 unit/render + 3 Chrome browser tests),
  lint clean, final FE production build passed. No full regression or live write E2E in this Wave.
- Five-width component checks cover 390/768/1024/1440/1920px; shared-sidebar navigation checks
  cover the desktop/tablet column breakpoints in one root/viewport. They are not real account sessions.
- Installed Node 20.17.0 is below Vite's required 20.19+/22.12+ range (build warned but completed).
  Use a supported version for future integration. Large bundle warnings remain; no performance sign-off.

## Acceptance still outstanding

| Status | Item | Required evidence |
|---|---|---|
| NOT VERIFIED | UI-10 Safari panels/scrolling | Human inspection of the new checkpoint: transparent rails, natural-height Home widgets, combined Profile/Workspace card, action rows, two/three-column navigation, long rails, footer, filters, back navigation, mobile/tablet and Profile/Messaging isolation. |
| NOT VERIFIED | UI-09 Safari and actual mobile devices | Human inspection of frozen source, including image full view, completion, disabled chat search, Auth/Admin and modal focus. |
| NOT VERIFIED | Live Learner/Tutor/Admin/Auth and file upload flows | Real authorized accounts/service responses; current test coverage does not prove live permissions or storage availability. |
| VERIFIED (local) | Messaging realtime, delivery/retry and session changes | SOCIAL-08 (2026-12-04): Messaging `e464beb0` REST send on Firebase `tutornet-dev`, two accounts, `messaging-realtime-smoke.mjs`. Baseline frozen; BE-041 (`c796e571` direct Firestore writes) must be agreed before merge. |
| VERIFIED (local) | Notification server mutations | SOCIAL-08: request → offer → accept events, mark read/all, polling (`notification-smoke.mjs`). Social mutations not re-run. |
| BLOCKED | Tutor activation, unsupported Profile fields, relationship-scoped profile access | Owner-provided contracts: BE-012/013/020/034. Keep honest unavailable/disabled UI. |
| BLOCKED | Chat unread counts/read receipts | Backend decision BE-039; do not invent Firestore/REST fields. |
| BLOCKED | Other unavailable features/configuration | Budget ranges/proposed rates/withdraw, graph lists/counts, Scheduling/Entitlement, Google sign-in and Admin API gaps; see source documents. |

## Useful source map

| Concern | Existing source |
|---|---|
| HTTP/session/query client | `src/shared/api/`, `src/entities/session/` |
| Profile / completion / privacy | `src/entities/profile/`, `src/features/edit-profile/`, `src/features/learner-profile-setup/` |
| Shared Layout (freeze) | `src/shared/ui/molecules/PageLayout.jsx`, `pageLayout.css`, `src/widgets/home-layout/` |
| Shared Request Card V2 | `src/entities/opportunity/ui/RequestPresentation.jsx` |
| Sidebar cache / counters | `src/widgets/profile-sidebar/ui/Workspace.jsx`, `HomeActivity.jsx`, entity useMyOffers |
| Matched requests | `src/pages/learning-workspace/`, `src/entities/opportunity/model/relationshipView.js` |
| Social | `src/entities/post/`, `src/widgets/home-feed/`, `src/features/create-post/` |
| Notifications | `src/entities/notification/`, `src/pages/notifications/` |
| Chat lifecycle / contract | `src/entities/chat/`, `src/features/start-chat/`, `src/pages/messaging/` |
| Admin / role guards | `src/widgets/admin-layout/`, `src/pages/admin/ui/AdminGuard.jsx`, `src/features/account-mode/ui/RequestRoleGuard.jsx`, router guards |

Read [BACKEND_ISSUES.md](BACKEND_ISSUES.md), [BACKEND_HANDOFF.md](BACKEND_HANDOFF.md), and
[integration/social-pr93.md](integration/social-pr93.md) together. Older issue entries describe
historic baselines; feature-branch fixes do not prove deployment/merge status. Do not redo a
completed UI Wave or treat the old inventory's mock/unavailable rows as current UI implementation.

The initial UI-06 commit remains on the delivery branch for audit; all current UI lives in the
source branch above. Decide a reviewed integration/delivery strategy in the next phase instead
of silently importing Backend code or mixing worktrees now.
