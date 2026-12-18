# Web FE–BE integration status

Evidence cutoff: 2026-12-14 for Notifications, source `0ac253b4f7bb78133240217aaccb8edbdb3efb89`. Other rows retain their 2026-12-04 cutoff at source `cbd941750ae5e5cac9568463c43d381824a89789`.
This matrix distinguishes source-level API support from a verified local database
flow. `VITE_API_URL` remains the only FE base URL and all HTTP calls use the shared
Axios client in `src/shared/api/client.js`.

| Feature | FE source | Mock found | Real API | DB-backed | Status | Evidence / gap |
|---|---|---|---|---|---|---|
| Identity auth/session | `src/features/auth`, `src/entities/session` | No runtime auth identity after this change | Yes | Not re-verified in this task | `API_INTEGRATED` | Real token/refresh/logout path retained; no local E2E evidence in this task |
| Learner Profile | `src/entities/profile`, `src/pages/my-profile` | No profile fallback | Yes | Prior local evidence exists; not rerun here | `API_INTEGRATED` | Unsupported fields remain disabled per `BACKEND_ISSUES.md` |
| Messaging | `src/entities/conversation/model/firebaseMessaging.js`, `src/entities/conversation/api/messagingApi.js` | Removed runtime demo conversations, local send/start, and demo-mode flag | Yes: `/api/v1/chat-token`, `/api/v1/conversations/**`, Firebase custom-token flow | Not verified here | `API_IMPLEMENTED` | Server-authoritative writes and Firebase config are source-backed; local member conversation/DB proof still required |
| Marketplace requests/offers | `src/entities/opportunity`, `src/features/create-tutor-request` | Runtime local create path is disabled; no fake success | Skill catalog lookup plus Marketplace create/update payload mapping implemented | No | `API_IMPLEMENTED` | Production maps catalog UUIDs, enum mode, numeric feeAmount and feeUnit; unequal budget ranges remain explicitly unsupported. See BE-021 |
| Feed/posts/media | `src/features/feed`, `src/entities/post` | Fixtures are test-only; production is empty/unavailable and upload/create reject explicitly | Backend Feed REST and five projection consumers are source-backed; no FE consumer was verified | No | `BLOCKED` | Upstream snapshot delivery and FE/DB E2E remain unverified; do not reintroduce fixtures |
| Network | `src/entities/user/model/networkStore` | People/network fixtures are test-only; production is empty | No verified FE API integration | No | `BLOCKED` | Backend contract/runtime not verified |
| Notifications | `src/entities/notification`, `src/features/notification-push` | Fixtures are test-only; production inbox and optional push use the authenticated Notification API | Yes: inbox/unread/read operations, device register/delete, and per-device conversation presence | Not verified end-to-end | `API_IMPLEMENTED` | Notification API and Web Push lifecycle are source-backed. Focused local source tests/build pass; DB-backed delivery and real Firebase/browser acceptance remain unverified. See [Notification integration guide](integration/notification-service.md) |
| Reviews | `src/entities/review` | No supported FE runtime data source verified | Scheduling→Review path is source-backed; strict completed-event status validation remains pending | No | `BLOCKED` | FE consumer and runtime/E2E proof remain unverified |
| Search | `src/features/search`, `src/pages/find-tutors` | No production fixture fallback verified | Search REST/rebuild and five-topic projection consumer are source-backed; no FE consumer was verified | No | `BLOCKED` | Upstream snapshot delivery and FE/DB E2E remain unverified; service runtime is not claimed |
| Subscription/quota | No supported FE flow verified | No supported FE flow verified | No | No | `BLOCKED` | Backend contract/runtime not verified |
| Scheduling | `src/entities/scheduling`, `src/pages/scheduling` | No runtime fixture fallback | Yes: authenticated paginated `GET /api/v1/sessions` | No | `SOURCE_READ_PATH` | Protected My Sessions route is actor-keyed and renders loading, empty, error, retry, and paginated states. Current Gateway source exposes GET availability, sessions, and session detail only. Booking/publishing/cancel/confirm/completion mutations are not Gateway-routed; no live or DB-backed behavior is claimed. |

## Local verification performed

The bounded source verification for this update passed:

| Test ID | Action | Result |
|---|---|---|
| FE-MSG-REAL-01 | Run real-mode boundary and messaging tests | 5/5 tests passed, exit 0 |
| FE-NOTIFY-WEBPUSH-01 | Reuse exact-source PR #229 Web Push verification on current dev | Focused Vitest 33/33 across 6 files; scoped ESLint, Vite build and local SPA/service-worker preview pass. No real Firebase/browser or Notification DB E2E. |
| FE-LINT-01 | Run `npm run lint` | 0 errors, exit 0 |
| FE-BUILD-01 | Run `npm run build` | Vite build passed, exit 0 |
| FE-UNIT-ALL-01 | Run `npm run test` | 755 passed, 11 skipped; one unrelated `tests/local-edge.test.js` suite is blocked by `SyntaxError: Invalid or unexpected token` while importing `scripts/local-edge.mjs` |
| FE-SCHEDULING-01 | Run the focused Scheduling page/API and navigation selector | 6/6 tests passed, exit 0; includes actor-switch cache isolation and no client actor ID in the API request |
| FE-SCHEDULING-LINT-01 | Run scoped ESLint over the ten Scheduling source/test files | 0 errors, exit 0 |
| FE-SCHEDULING-BUILD-01 | Run `npm run build` | Vite production build passed, 450 modules; large-chunk advisory only |

These are unit/source gates, not functional E2E. No WireMock, fixture HTTP,
credentialed Browser E2E, DB read-after-write, or event proof is claimed here.
The next required local E2E evidence is an approved real Identity session and
member conversation fixture routed through the local Gateway/services.

The local functional runner is therefore `BLOCKED` at the environment boundary:
the frontend source gates pass, but `scripts/local-edge.mjs` cannot currently be
loaded by its existing test entrypoint. This task did not modify that runner or
claim service/DB E2E from the source-only evidence.

## Runtime mock policy

The production Web path no longer has demo modes or fabricated business success.
Messaging, feed, network, notification, Marketplace create, and social-content
fixtures are test-only; production receives real API results or explicit empty,
unavailable, or contract-gap states. Fixture data used by isolated tests is not a
production data source.
