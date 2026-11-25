# TutorNET icon system

Scope: `frontend/web`. Audit date: 31 October 2026.

## Decision

Use the existing local SVG set in `src/shared/ui/icons`. There is no installed third-party icon package in package.json; no dependency change is needed. Lucide React is not adopted in this change. Do not rename or redraw consistent icons solely to match a different library.

All functional outline icons use a 24 × 24 viewBox, stroke 1.8, round caps/joins, no fill, and currentColor. The local factory and EyeIcon share the stroke token. SVGs are decorative (aria-hidden, focusable=false); put the accessible name on the containing control.

| Role | Size | Usage |
| --- | --- | --- |
| Navigation | 24px | Home, Network, Requests, Messaging, Notifications |
| Button | 20px | Compose, Save, Share, More, dialog close, photo/document actions |
| Small | 16px | Search in inputs, back, remove/dismiss, filter disclosure |
| Existing compact exception | 14px | Status badge, selected chip check, location pin; retain constrained footprints |
| Empty state exception | 28px | Messaging message glyph within existing circular container |

Use `size="navigation"`, `size="button"`, or `size="small"` on local AppIcons; explicit className remains supported for existing compact and empty-state uses. Size affects glyphs, not control hit areas.

## Audit findings and safe corrections

- AppIcons and EyeIcon already agree on outline style and 1.8 stroke. Preserve shapes.
- Navbar previously used 20px; now 24px within the existing buttons.
- Network dismiss and removable chips used font-dependent ×. They now reuse CloseIcon; dialog, post dismiss and attachment removal already used it.
- Back in Messaging and opportunity detail used a font arrow. Both now use ArrowLeftIcon with the existing text, handler and route.
- Messaging empty state used an envelope glyph. It now reuses MessageIcon.
- Profile uploader camera had stroke 2. It now uses CameraIcon with the same geometry, dimensions and container.
- PostHeader More/Hide/Follow and PostActionBar controls lacked explicit keyboard focus styles. Add token-based focus and hover feedback without changing hit areas.
- Existing shared icon-action interaction token now expresses disabled opacity and prevents pointer feedback on disabled native buttons.
- File/photo attachments already use FileIcon and PhotoIcon consistently. No paperclip is introduced.
- Share already uses the same SendIcon in post and opportunity actions. Keep that established mapping.
- Save/Saved consistently use BookmarkIcon; saved fill and aria-pressed communicate state. Like uses fill only when liked.
- Follow/Following consistently use text (+ Follow / Following), including aria-pressed. Apply/Withdraw also use text labels. Do not add wider icons to these controls in this pass.

## Colors and interaction

Icons inherit currentColor from their parent. Active navigation, selected/save/like/follow states use the existing primary maroon token. Neutral icon controls use stone tones; hover and focus remain on the containing control, not the decorative SVG. Disabled native controls retain their disabled attribute and receive reduced opacity through the existing shared interaction token. Status colors remain semantic (accepted/declined/pending), with accompanying text.

## Preserved exceptions and incomplete surfaces

- GoogleIcon is a filled multicolor brand asset; do not normalize its paths or colors.
- TutorNET logo, avatars, uploaded images, hero illustration, and SVG assets are unchanged.
- AvatarUploader's 36px user silhouette remains a portrait fallback with stroke 1.5; it is excluded from functional icon replacement.
- Rating stars, the profile menu caret and recommendation text arrow remain typographic decoration; migrating them is deferred to avoid changing existing text metrics.
- Compact 14px status/check/pin icons remain at their existing sizes.
- Notifications and My Profile routes are currently placeholders. Their shared navbar icons are covered; this task does not invent new page content.

## Functional mapping

| Function | Existing standard |
| --- | --- |
| Home / My Network / Find Requests | HomeIcon / UsersIcon / BriefcaseIcon |
| Messaging / Notifications / New message | MessageIcon / BellIcon / ComposeIcon |
| Save and Saved | BookmarkIcon (filled only when saved) |
| Share | SendIcon on post and opportunity actions |
| Follow and Following | Existing text labels with aria-pressed |
| Search / More / Close | SearchIcon / MoreIcon / CloseIcon |
| Apply and Withdraw | Existing text labels |
| Back | ArrowLeftIcon |
| Attach document / photo | FileIcon / PhotoIcon |
| Profile photo upload | CameraIcon |
| Password visibility | EyeIcon |

## Source inventory

All functional SVG definitions live in AppIcons.jsx and EyeIcon.jsx; GoogleIcon.jsx is the brand exception. Inline portrait fallback in AvatarUploader.jsx is intentionally retained.

The following inventory lists source files that import or render icons, including shared components. Paths are relative to frontend/web/src.

| File | Icon references |
| --- | --- |
| `features/auth-login/ui/LoginForm.jsx` | EyeIcon, GoogleIcon |
| `features/auth-register/ui/RegisterForm.jsx` | GoogleIcon |
| `features/opportunity-actions/ui/OpportunityActions.jsx` | SendIcon |
| `features/opportunity-filter/ui/FilterSection.jsx` | ChevronDownIcon |
| `features/opportunity-filter/ui/OpportunityFilters.jsx` | CloseIcon |
| `pages/find-requests/ui/FindRequestsPage.jsx` | SearchIcon |
| `pages/messaging/ui/MessagingPage.jsx` | ArrowLeftIcon, ComposeIcon, MessageIcon, SearchIcon |
| `pages/my-network/ui/MyNetworkPage.jsx` | CloseIcon |
| `pages/opportunity-detail/ui/OpportunityDetailPage.jsx` | ArrowLeftIcon |
| `pages/opportunity-detail/ui/ProfileMatchCard.jsx` | CheckIcon |
| `shared/ui/atoms/Chip.jsx` | CheckIcon, CloseIcon |
| `shared/ui/atoms/SaveButton.jsx` | BookmarkIcon |
| `shared/ui/atoms/TextField.jsx` | EyeIcon |
| `shared/ui/atoms/offerStatusConfig.js` | CheckIcon, ClockIcon, CloseIcon |
| `shared/ui/molecules/AvatarUploader.jsx` | CameraIcon |
| `shared/ui/molecules/Dialog.jsx` | CloseIcon |
| `shared/ui/molecules/PostActionBar.jsx` | CommentIcon, SendIcon, ThumbUpIcon |
| `shared/ui/molecules/PostHeader.jsx` | CloseIcon, MoreIcon |
| `widgets/app-header/model/navItems.js` | BellIcon, BriefcaseIcon, HomeIcon, MessageIcon, UsersIcon |
| `widgets/app-header/ui/AppHeader.jsx` | SearchIcon |
| `widgets/home-feed/ui/PostAttachments.jsx` | CloseIcon |
| `widgets/home-feed/ui/PostComposerActions.jsx` | FileIcon, PhotoIcon, PlusCircleIcon |
| `widgets/home-sidebar/ui/RecommendedOpportunities.jsx` | BookIcon, PinIcon |

## Verification

Run lint, production build and Vitest from frontend/web. The Messaging browser fixture covers 1440, 1280, 768 and 390px, including 24px navigation geometry, decorative SVG accessibility, active maroon color, keyboard outline, compose, back navigation and overflow. Network browser coverage exercises dismiss and follow controls. Disabled dialog and saved/unsaved controls are covered by rendered accessibility/state assertions. Hover styles are checked structurally; physical pointer hover is not automated in the current fixture.

## Files changed in this pass

Source:
- src/shared/ui/icons/AppIcons.jsx
- src/shared/ui/icons/EyeIcon.jsx
- src/shared/ui/icons/iconTokens.js (new)
- src/shared/ui/interactionTokens.js
- src/shared/ui/atoms/Chip.jsx
- src/shared/ui/molecules/AvatarUploader.jsx
- src/shared/ui/molecules/PostHeader.jsx
- src/shared/ui/molecules/PostActionBar.jsx
- src/widgets/app-header/ui/AppHeader.jsx
- src/pages/my-network/ui/MyNetworkPage.jsx
- src/pages/my-network/ui/network.css
- src/pages/messaging/ui/MessagingPage.jsx
- src/pages/messaging/ui/messaging.css
- src/pages/opportunity-detail/ui/OpportunityDetailPage.jsx

Tests:
- tests/icon-system.test.js (new)
- tests/filter-presentation.test.js
- tests/find-requests-labels.test.js
- tests/opportunity-detail-ui.test.js
- tests/fixtures/messaging-browser.jsx

Documentation:
- docs/icon-system.md (new)

Validation results: lint PASS; build PASS (existing Node version and bundle size warnings); default Vitest run 280 PASS / 5 SKIPPED. Explicit Chrome runs for Messaging, Network and Composer: 3 PASS, including four widths for Messaging and Network.

Additional Chrome layout checks: shared PostHeader height/body alignment PASS; existing Find Requests toolbar/fade fixture FAIL at tests/post-header-layout.test.js:126 because the dumped DOM contains no measurements element. The same failure was observed before this icon pass. Total explicit browser checks: 4 PASS / 1 FAIL.
