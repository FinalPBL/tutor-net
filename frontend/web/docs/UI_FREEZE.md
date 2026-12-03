# TutorNET Web — UI Freeze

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

Prepared 2026-12-04 (Asia/Ho_Chi_Minh). UI-10 source is frozen for Safari review; final visual acceptance and live FE–BE acceptance remain pending.

- Development worktree: `/Users/minhthu/Documents/tutor-net-fe-social`.
- Branch: `integration/fe-social-pr93`.
- UI-10A refined source checkpoint: **`b847b11f3d0ef3699931951807d9cfb2d3322997`**; continued from clean `413d7dfd`. The existing Workspace navigation from `485df109` is preserved. No separate UI-10B changes were present.
- UI-09 source checkpoint: **`b995aeaaec2495054acd44022447659df1056b1d`**.
- UI-09 starting point: `2223078f` (UI-08).
- The following freeze commit changes documents only. Resolve its hash with
  `git log -1 --format=%H -- frontend/web/docs/UI_FREEZE.md` from the repository root.
- Eventual handoff branch `integration/fe-be-v2` remains at `0b69c53`; it is NOT the UI source of truth.
- Vite port 5173 was verified to run from this development worktree. No service was started.
- No push, merge, rebase, branch switch, Backend change or FE–BE integration was performed.

## Checkpoints

| Wave | Commit | Scope |
|---|---|---|
| UI-00 | `ed059c57` | Design tokens |
| UI-01 | `7c4fd0b4` | Shared Button / Navbar |
| UI-02 | `548acc08` | StatusBadge / MetaTag |
| UI-03 | `0b7fbffa` | Find Requests compact cards |
| UI-04A | `3e5cbdd6` | PageContainer / safe sidebars |
| UI-04B | `9263ca53` | Shared request presentation |
| UI-05 | `ec6eba81` | Quick Links / Home / Network / KPI |
| UI-06 | `59381b57` | Profile sections (original 0b69c53 preserved) |
| UI-07 | `dfa506dc` | Learning/Teaching / FE-DATA-01 |
| Request Card V2 | `b16baeb9` | Icon metadata / raw title / posted footer |
| UI-08 | `2223078f` | Social / Notifications / Messaging presentation |
| UI-09 | `b995aeaa` | Final polish / responsive / accessibility |
| UI-09 freeze docs | `d5bbdf58` | Freeze / Claude handoff |
| UI-10 panels | `cc851aff` | Continuous full-height shared sidebar panels |
| UI-10 navigation | `485df109` | Personal Workspace / real Profile actions |
| UI-10A Safari refinement | `b847b11f` | Transparent full-height rails / natural-height cards / action rows |

Regression fixes are preserved: `1c4966e` (sidebar labels/application track overflow) and
`45cd7eb8` (same sidebar X/Y/width between two/three-column routes). Source recovery retained
Copilot UI-00–03 and cherry-picked the original UI-06 without moving the original handoff branch.

## UI-10 refinement

- After Safari feedback at `413d7dfd`, Shared HomeLayout keeps full-height transparent rails.
  White cards size naturally to their contents. Profile and Workspace share one card with a light
  divider; footer immediately follows that card, outside its white surface. Right-side real widgets
  keep natural-height cards. No filler data, widgets or white surface stretching to the viewport bottom.
- At widths >=1024px, fitting transparent rails fill the available height below the measured Navbar,
  preserving the existing outer padding and sidebar track formula. Only the center main scrolls;
  its sticky toolbar uses a zero offset within that scroll region. Main is keyboard-focusable.
- When either rail exceeds the available height, the layout uses document scrolling, with
  the Navbar sticky and every sidebar section reachable. Resize/content changes re-evaluate this.
  Tablet/mobile keep document flow without forced panel height. Two-column routes reserve no right rail.
- Shared scroll restoration follows the active document/main scroll owner, preserving FIX-21
  return-to-list positions. API/query/cache/session behavior is unchanged.
- Profile's default Sidebar and Messaging's dedicated layout remain outside the panel opt-in.
  No page-specific card rewrites, Backend changes, services, push or merge.

### Final navigation refinement

- Navbar remains the main page navigation. Shared Quick Links was removed; no routes or business
  functions were removed. Tutor Workspace provides View My Profile, Edit Profile (when Profile data
  exists), and Account Settings. Learner Workspace adds Create Request and My Profile.
- Create Request uses the existing `/learn/create-request` flow with the unchanged Learner role
  guard, Profile availability/completion check and real request form. No direct mutation bypass.
- Workspace uses compact icon/action/chevron rows with hover and visible keyboard focus, preserving
  all action targets and role guards. Card styling is local to actual cards; the old sidebar-wide
  Card context is removed.
- Edit Profile and Account Settings navigate to `/me` with navigation state consumed by both
  Profile modes, opening the existing editor/settings. Profile layouts and form behavior are retained.
- Incomplete Learner profiles keep the completion action; complete profiles omit the extra completion
  block. No Saved Posts action is shown: there is no supported saved-list route.
- Application Summary, Listed Rate and People suggestions remain contextual right-side Home widgets;
  other page overviews/relationships keep their current real sources. Listed Rate is no longer repeated
  in the left Workspace. FE-DATA-01 cache scoping/loading/unavailable/zero distinctions are covered
  through the right-side summary using the existing useMyOffers query.

## UI-09 changes (previous checkpoint)

- Published post images keep their aspect ratio, have a 480px maximum height, and link to the
  same signed URL in a new tab for full viewing. No new image/API/upload path.
- Profile hero/sidebar share a lighter Burgundy cover; hero geometry remains FIX-20.
- Learner Completion has compact headings/spacing, consistent required-field rows and shared
  CTA tokens; completion calculation, unsupported fields, upload, validation and navigation unchanged.
- Auth/Login/Register CTAs use 8px corners. The pre-existing unimplemented Google controls are
  disabled with an explanation; no OAuth success/session is simulated.
- Conversation search is disabled and explained when Messaging is not configured, including
  the case of cached conversations. No Firebase configuration or listeners were enabled.
- Closed footer dialogs stay hidden. Modal focus return/body scroll locking use the owning
  document/window. Admin account menu supports arrows/Home/End/Escape and returns focus.
- Shared Layout CSS/PageContainer and the relationship grouping/Message lifecycle are unchanged.

## Evidence and acceptance

VERIFIED means the evidence named in the row, never an inferred live service pass.
NOT VERIFIED means execution/acceptance is still needed. BLOCKED means a required contract or
external configuration/decision is missing; UI code must not fabricate a substitute.

| Status | Scope | Evidence / limit |
|---|---|---|
| VERIFIED | Desktop Safari UI-00–08 within the existing runtime | User sign-offs: `59381b5`, `45cd7eb8` (UI-04/05/REG-03), `b16baeb9` (UI-07/FE-DATA-01/V2), `2223078f` (UI-08). Does not cover unavailable services. |
| VERIFIED | UI-09 targeted automated gate | 210 unit/render tests across 8 selected files and 3 browser tests: 213 distinct passing tests across the targeted runs. No full regression. |
| VERIFIED | Responsive component geometry | Chrome headless: 390/768/1024/1440/1920px for Learner/Tutor presentation, Completion, Auth/Admin shells, Social/chat presentation, full-image sizing, disabled search and modal/menu focus. These are isolated component checks, not authenticated service E2E. |
| VERIFIED | Shared sidebar alignment | Navigation in the same root/viewport at 768/1024/1440/1920px between the eight shared-layout route shapes; previous 390px stacked-layout overflow/CTA checks retained. UI-09 evidence; UI-10 geometry is rechecked below. |
| VERIFIED | Accessibility checks | Named controls, tab/panel semantics, keyboard menu navigation, dialog hidden/open/cancel/focus return, disabled unsupported controls, original role guards and completion rules. Not a WCAG certification. |
| VERIFIED | Lint / final FE production build | Changed JS/JSX and new files lint clean; `npm run build` passed after final Auth edits. |
| VERIFIED | UI-10 navigation targeted gate (previous checkpoint) | Final refinement: 53 unit/render tests across 5 selected files plus 1 Chrome browser test: 54 distinct tests. Initial panel checkpoint had 97 targeted tests. Changed JS/JSX lint and diff whitespace check pass. No full regression. |
| VERIFIED | UI-10 panel/scroll geometry | Chrome isolated real presentation components for both Tutor and Learner at 390/768/1024/1440/1920px: equal available rail heights, natural-height white cards and footer directly after content, long-content fallback/recovery, reachable CTAs, no horizontal overflow, no forced mobile/tablet height. Navigation between eight shared route shapes at 768/1024/1440/1920px preserves rail X/Y/width and frees the missing right track. Feed scrolling keeps Navbar/rail stationary; document scrolling reaches oversized rail ends. Workspace links and Profile edit/settings opening are checked for both roles. Scroll restoration checked on desktop; virtual-time fixture explicitly dispatches a scroll event. No live account/service acceptance. |
| NOT VERIFIED | UI-10 Safari acceptance | Inspect the revised transparent rails, compact cards/action rows, real long sidebars, center scrolling and back navigation at the new checkpoint. Automated Chrome geometry is not Safari approval. |
| VERIFIED | UI-10 production build (previous checkpoint) | `npm run build` passed at final source `485df109`; Node version and large-chunk warnings remain. |
| VERIFIED | UI-10A refinement targeted gate | 60 unit/render tests across 3 files plus 1 Chrome browser test (61 distinct); related lint/diff check clean. Both roles/five widths, action icons/focus styles, shared Profile+Workspace card, footer spacing, scroll fallback and navigation alignment. |
| NOT VERIFIED | UI-10A production build | Not rerun: this feedback pass requests targeted tests/lint. Prior build evidence is explicitly scoped to `485df109`. |
| NOT VERIFIED | UI-09 Safari acceptance | Needs user inspection of the new checkpoint; previous desktop approvals do not automatically approve UI-09. |
| NOT VERIFIED | Real mobile devices / Safari at all five sizes | Automated Chrome widths are not device/assistive-technology or Safari evidence. |
| NOT VERIFIED | Live Admin/Auth/CRUD/uploads after freeze | Guard/unit/layout coverage does not replace real role sessions or service-backed write flows. No test accounts or API writes were created for UI-09. |
| NOT VERIFIED | Notifications service changes, social server effects, actual storage links | Existing hooks retained; only presentation/cache/unit/browser behavior checked in this Wave. |
| NOT VERIFIED | Messaging/Firebase realtime and REST delivery/retry/session lifecycle end-to-end | No Messaging service/Firebase activation. Contract/session tests alone are not live verification. |
| BLOCKED | Missing contracts/configuration | See the gap list and the Claude handoff. No fake unread counts, read receipts, following counts or private-profile bypass. |

Build cautions: the installed Node is 20.17.0; Vite warns it requires 20.19+ or 22.12+.
Build succeeded, but the next environment should use a supported Node version before integration.
Entry (~839 KB after UI-10) and Firebase (~584 KB) chunks exceed the 500 KB warning threshold; bundle
splitting was not changed in a UI-polish Wave. Production performance remains NOT VERIFIED.

## UI-10A refinement targeted gate

```sh
CHROME_BIN='/Applications/Google Chrome.app/Contents/MacOS/Google Chrome' npx vitest run --maxWorkers=1 --no-file-parallelism tests/layout-regression-browser.test.js tests/mock-ui.test.js tests/profile-sidebar.test.jsx tests/ui05-sidebar.test.jsx
```

The browser test bundles an isolated fixture into a temporary directory; it does not start a service
or replace the production build. Earlier UI-10 navigation/build evidence belongs to `485df109`.

## UI-09 targeted gate (historical)

Run from `frontend/web`; keep one worker to limit RAM:

```sh
npx vitest run --maxWorkers=1 --no-file-parallelism tests/ui09-polish.test.jsx tests/profile-completion.test.jsx tests/profile-validation.test.jsx tests/admin-guard.test.jsx tests/auth-remediation.test.jsx tests/ui08-presentation.test.jsx tests/unavailable-features.test.jsx tests/tutor-my-profile.test.jsx
CHROME_BIN='/Applications/Google Chrome.app/Contents/MacOS/Google Chrome' npx vitest run --maxWorkers=1 --no-file-parallelism tests/ui09-browser.test.js tests/ui08-browser.test.js tests/layout-regression-browser.test.js
npm run build
```

Browser tests are opt-in and must not be reported as passed when CHROME_BIN is absent.
UI test inputs never enter production state. No Backend adapters/fallbacks were added to the app.

## Contract gaps and deferred acceptance

These are carried-forward frontend records, not a new Backend audit or deployment claim:

- [BE-012](BACKEND_ISSUES.md#be-012): no self-service Tutor activation/application API.
- [BE-013](BACKEND_ISSUES.md#be-013): unsupported Profile fields remain disabled/absent;
  learner interests/learning goal are not saved as though the contract supported them.
- [BE-020](BACKEND_ISSUES.md#be-020): Profile validation/completion semantics need owner agreement;
  existing learner missingFields/visibility logic remains the source, not onboardingStatus alone.
- [BE-024](BACKEND_ISSUES.md#be-024): no budget range/proposed offer rate/withdraw contract.
  Do NOT misread the historic entry as the current FE having no server filters: subject/grade,
  X-Has-Next and relationship opportunityId are already consumed from the feature-branch contract.
- [BE-033](BACKEND_ISSUES.md#be-033): Firebase/Messaging configuration and real realtime acceptance pending.
- [BE-034](BACKEND_ISSUES.md#be-034): matched-partner profile access remains published-profile only;
  a relationship is not permission to bypass a 404 or fetch private fields.
- [BE-035](BACKEND_ISSUES.md#be-035): no public-profile follow-state API; follow stays limited to supported sources.
- [BE-039](BACKEND_ISSUES.md#be-039): chat unread counts/read receipts await Backend agreement.
- Following/follower/connection list/count APIs, Scheduling/Entitlement, Google sign-in configuration
  and Admin search/totals/audit/permission gaps: follow existing [Backend handoff](BACKEND_HANDOFF.md).
- Security/runtime follow-ups BE-027/029/030/031/037 and older resolved-local issues require the next
  integrator to check current branches/runtime; this Wave neither fixes nor reclassifies them.

## Freeze rule

Do not redesign approved pages or mutate Backend/contracts to simplify the UI. Keep one real API
client/base URL, real role/session gates and the existing query keys/invalidation. Integration is
handed to Claude Code separately via [CLAUDE_CODE_HANDOFF.md](CLAUDE_CODE_HANDOFF.md).
UI-10 completes the explicitly authorized refinement. Stop for user Safari acceptance; no integration or further UI work starts automatically.
