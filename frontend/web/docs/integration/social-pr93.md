> **UI-08 (2026-12-04).** Social uses separate published-photo/attachment preview sizing,
> aligned Like/Comment/Save/Share controls and the existing owner menu/confirmation. Notifications
> have compact type/read-state rows and retryable compact errors without repeated unavailable badges.
> Messaging presentation distinguishes incoming/outgoing and pending/failed/retry, keeps search,
> selection and mobile back navigation, and has a compact mobile unavailable state. No unread
> count/read receipts are invented. REST, polling, optimistic mutations, Firebase listeners and
> session lifecycle are unchanged. No services/Firebase enabled. Live service and Safari visual
> QA remain NOT VERIFIED for UI-08 until inspected with the real configured services.

> **UI-REG-03 (2026-12-04).** HomeLayout routes share a 1600px outer frame and the same
> desktop sidebar track width for two and three columns. Removing the right rail expands only
> the main track. Stable document scrollbar space avoids route-length shifts. Profile/Messaging
> retain their specialized layouts. Browser tests navigate between all eight shared-layout route
> shapes in one viewport/root; Safari visual QA remains pending.

> **UI-05 (2026-12-04).** Shared Quick Links consolidates sidebar navigation and preserves
> role-specific routes. Home moves the real application overview/listed rate to the right rail.
> Application overview uses a 2×2 StatGrid (Total/Pending/Accepted/Closed), retaining the existing
> acceptance calculation. Network availability notices are combined; empty suggestions remain
> distinct from service failure. Owner post deletion moves to a keyboard-accessible overflow menu
> with the existing confirmation and mutation; feed ranking notices and post borders are compact.
> Regression fix `1c4966e` passed browser geometry checks; Safari visual QA remains NOT VERIFIED.

# Social integration of PR #93 into the current Frontend

Tracking document for branch `integration/fe-social-pr93` (worktree
`/Users/minhthu/Documents/tutor-net-fe-social`), started 2026-12-03.

- **FE baseline:** `integration/fe-be-v2` @ `dbe0139` (PR #86, not merged yet). The current FE is the
  source of truth for UI/UX; the Frontend of PR #93 is **not** merged.
- **Backend source:** PR #93 `integration/social-main-e2e` @ `54e49a9` (unchanged since the audit of
  2026-12-03), read-only worktree `/Users/minhthu/Documents/tutor-net-pr93-be`. No Backend source,
  migration, service credential or Gateway configuration is changed by this work.
- **Rules:** real APIs only, no mock or sample data, one Social Feed data layer (`entities/post`),
  no bypass of authentication, authorization or profile privacy.

## Wave status

| Wave | Scope | Status |
|---|---|---|
| SOCIAL-00 | Foundation: runtime, local edge routes, tracking | **Done** |
| SOCIAL-01 | Social Content on `entities/post` (posts, image, likes, comments, delete) | **Done** |
| SOCIAL-02 | Author name, avatar and time; ProfileLink | **Done** (published authors only, BE-034) |
| SOCIAL-03 | Comment likes, pagination, authors | **Done** |
| SOCIAL-04 | Follow / Unfollow | **Done** (Feed items and suggestions; no follow-state API for profiles) |
| SOCIAL-05 | People you may know, My Network | **Done** (follow lists: BACKEND_CONTRACT_GAP) |
| SOCIAL-06 | Feed ranking | **Done** |
| SOCIAL-07 | Messaging / Notification JWT re-check | **Done** — Notifications opened; Messaging stays **Blocked** (BE-033) |

## SOCIAL-00 — Foundation

### PR #93 Backend re-check against the audit (head `54e49a9`, no new commit)

| Audit item | Status on `54e49a9` |
|---|---|
| Feed migration `V3__create_feed_author_snapshots` below applied `V300` (inbox) | **Open** — not an issue on a new Feed database; existing Feed databases fail validation |
| Gateway routes for the new APIs are not committed (only injected by `start.py`) | **Open** |
| Feed → Profile machine token minted from the Identity private key, 2 h expiry | **Open** — Identity has no client-credentials issuance; not reproduced here (see Runtime) |
| CI: Trivy (Feed, Messaging, Notification), Identity C04/A04, Gitleaks | **Open** |
| `/profiles/{id}/summary` and `/profiles/directory/lookup` return published profiles only | By design — BE-034 stays **Blocked** |
| No API to read follow state (following / followers / "do I follow X") | **BACKEND_CONTRACT_GAP** (new, see SOCIAL-04) |
| Feed items carry no `likedByActor` | Contract fact (see SOCIAL-06) |

### APIs (PR #93) used by the FE

| Service | Endpoint | Notes |
|---|---|---|
| Social Content | `GET/POST /posts`, `GET/DELETE /posts/{id}`, `PUT/DELETE /posts/{id}/like`, `GET /posts/{id}/image-url`, `POST /images/upload-url` | existing |
| Social Content | `GET/POST /posts/{id}/comments` (newest first, `page`, `size`), `DELETE /comments/{id}` | comments now carry `likeCount`, `likedByActor` |
| Social Content | `PUT/DELETE /comments/{id}/like` → `{ liked, likeCount }` | new |
| Profile | `GET /profiles/{id}/summary`, `POST /profiles/directory/lookup` (≤ 30 ids) → `{ userId, fullName, avatarUrl, role }` | new; published profiles only, unknown ids omitted |
| Feed | `GET /feed?itemType=SOCIAL_POST&limit=1..50&cursor=` → `{ items, nextCursor, hasMore }` | item: `sourceId`, `authorUserId`, `followedAuthor`, `publishedAt`, `payload { contentPreview, imageObjectKey, likeCount, commentCount, authorName?, authorAvatarUrl? }` |
| Social Graph | `PUT/DELETE /me/following/{userId}`, `GET /me/suggestions` | suggestions need Neo4j |

Only the owner can delete a post or a comment (`SocialContentUseCase.requireOwner`).

### Runtime (lightweight, local only)

`~/.tutornet-local/social-stack.sh` (outside the repository) runs the PR #93 jars from
`~/.tutornet-local/jars-pr93` (built from `54e49a9` with `-DskipTests`) next to the baseline Identity:

| Mode | Starts | Extra memory (approx.) |
|---|---|---|
| `content` | Identity, Profile (PR), Social Content (PR), edge, Vite — no Kafka | ~0.9 GB JVM + DB/S3 containers |
| `feed` | + Kafka (low heap), Feed (PR) with a **new** `feed_db` | + ~0.7 GB |
| `graph` | + Social Graph (PR) with a **new** `social_graph_db` and Neo4j 5.26 (heap ≤ 256 MB) | + ~0.7 GB |
| `market` | Skill + Marketplace (tutor Home requests) | + ~0.45 GB |

- Existing databases are kept: Social Content applies the additive `V310`/`V311` migrations to the
  local `social_content_db`; nothing is reset.
- **Service credential:** Feed is started **without** `feed.integration.profile-base-url`, so its
  Profile author adapter is not created (`FeedService` takes it as `Optional`). No token is minted
  from the Identity private key. Author names come from the FE's own `directory/lookup` call with
  the user's token, and Feed still receives `profile.changed` events through Kafka.
- **Local edge** (`scripts/local-edge.mjs`, FE dev tool, not Gateway production config): routes
  added for `profiles/{uuid}/summary`, `profiles/directory/lookup`, `comments/{id}/like`, `feed`,
  `me/following/{uuid}`, `me/suggestions`; new upstreams `feed` `:8088` and `graph` `:8089`.

### Checks

- `content` mode started on the existing local data (Identity baseline, Profile and Social Content
  from PR #93); `summary` 200 for a published tutor and 404 for unpublished profiles, `lookup` omits
  unpublished ids, posts and images still listed.
- `tests/local-edge.test.js`: 109 passed (new routes, narrow patterns, upstream defaults).

## SOCIAL-01 to SOCIAL-03 — Social Content, author profile, comments

Backend: PR #93 `54e49a9` jars (Profile, Social Content) on the `content` runtime.

- **One data layer** (`entities/post/model/socialQueries.js`): posts, detail (`GET /posts/{id}` for
  the viewer's like state when a list entry does not carry it), image URL, create (text or one
  image through the presigned upload), like/unlike, delete, comments and comment likes. Cache keys
  `['social', <sub>, …]`, dropped on a session change. A change to a post (like, comment count,
  delete) patches every cached copy in place (`patchSocialPost`, `removeSocialPost`): no list
  refetch, nothing moves on screen. Likes (post and comment) show at once and roll back on error.
- **Authors** (`entities/profile/model/profileDirectory.js`): `usePersonCard` reads
  `POST /profiles/directory/lookup`; all ids asked for in one tick go in one request (≤ 30 per
  request), one cache entry per person, 5 min fresh. The viewer's own posts use their own Profile
  (name, photo, link to My Profile). Another author is shown only from the directory card (name,
  signed photo, role, link through the existing public profile routes); without a card the author
  is "TutorNET member" with no link and nothing guessed. `PostHeader` gains `authorHref`, `avatar`,
  `publishedAt` (`<time>` with the exact date on hover) and a pending state for Follow.
- **Comments** (`SocialPostCard`): 10 per page from the API (newest first), shown oldest → newest
  with "View earlier comments (n)"; name, photo and time per comment; Like / Liked with the count;
  Delete only on the viewer's own comments (Backend: owner only). Fetched when opened; no polling.
- **Not brought back:** the mock `createPost.js` and `PostCard.jsx` deleted in Wave 0; the composer
  keeps posting through `useCreateSocialPost`.

**Checks:** eslint clean; Vitest (related files) 198 passed, including
`tests/social-content-pr93.test.js` (batched lookup and its 30-id split, author cases, comment
fields, in-place cache updates). Browser smoke `e2e/selenium/smoke/social-pr93-smoke.mjs content`
in Chrome, two smoke accounts: text and image posts (image shown from its signed URL); own name and
link; an unpublished author shown neutrally without a link; exact time; 12 comments paged 10 + 2 in
chronological order; a published commenter linked to `/tutors/{id}`; comment like persisted after
reload and undone; post like/unlike; own comment and own post deleted from the UI; every post the
run created removed. **PASS.**

## SOCIAL-06 — Feed (with the SOCIAL-04/05 FE code)

Backend: PR #93 `54e49a9` jars on the `feed` runtime (Kafka low heap, Feed with a new `feed_db`).

- **Runtime finding:** Social Content `application-local.yml` pins `platform.messaging.kafka.enabled:
  false`, so `KAFKA_ENABLED=true` alone left 50 events `PENDING` in its outbox. The launcher now also
  sets `PLATFORM_MESSAGING_KAFKA_ENABLED` (as PR #93 `start.py` does); all 50 were then published
  and projected. No Backend file changed.
- **Home order = Feed** (`useHomeFeed`, `GET /feed?itemType=SOCIAL_POST&limit=10`, cursor paged,
  not refetched on focus, never polled). Each Feed entry is a 500-character preview without the
  viewer's like: `SocialPostCard` reads the post itself once (`GET /posts/{id}`, cached 60 s) for
  the full text, image key, counts and like; one request per rendered post, at most one page (10)
  at a time. Images are requested only for posts whose Feed payload has `imageObjectKey`. A post
  deleted before the Feed caught up (detail 404) is hidden.
- **Eventual consistency:** a post created here is added to `['social', sub, 'pending']` and shown
  first at once; it leaves that list when the Feed returns it. A Feed that has not received the
  event yet is never reported as a failed post.
- **Fallback:** when the Feed is not reachable (no response, 404, 502–504) the Home shows the newest
  Social Content posts with the notice "Ranking is not available right now; showing the newest
  posts."
- **Tutors:** OPEN Marketplace requests are slotted in by time between the ranked posts
  (`pages/home/model/mergeRanked.js`), never re-ordering them; a Marketplace failure is a notice
  above the feed and no longer hides the posts.
- **Follow (SOCIAL-04 FE):** `features/follow-user` `useFollow` (PUT/DELETE `/me/following/{id}`);
  optimistic on every loaded post of the author and in suggestions, rolled back with a message on
  failure; no refetch, so nothing moves. Offered **only on Feed items**, the one place where the
  Backend tells whether the viewer follows the author (`followedAuthor`). Not on public profiles:
  no API says whether the viewer follows that person.
- **People you may know / My Network (SOCIAL-05 FE):** `entities/social-graph` `useSuggestions`
  (`GET /me/suggestions`, never polled) rendered by `SuggestedPeople` (name, signed photo, role,
  mutual follows, profile link, Follow) on Home (3) and My Network (all). When the Social Graph is
  not reachable: "Suggestions are not available right now." Following / followers / connections
  lists stay *Not available yet*: **BACKEND_CONTRACT_GAP** — no API lists them.

**Checks:** eslint clean; build passed; Vitest (related files) 178 passed (Feed normalizer, ranked
merge, pending posts, in-place follow state, suggestions rendering; Wave 0 network tests updated to
the Social Graph contract). Browser smoke in Chrome:
`social-pr93-smoke.mjs feed` **PASS** (new post shown at once from `social-content`; both posts
projected through Kafka; full text of a long Feed entry; author named from the directory and linked
to `/tutors/{id}`; Follow with the Graph down fails visibly and rolls back; suggestions unavailable
notice; Home order from Feed) and `fallback` **PASS** with the Feed stopped.

**Backend observation:** Feed sends `marketplace.events.v1` records to `marketplace.events.v1.DLT`
(44 of 63 behind); the cause is not logged because logback fails with "The name 'requestId' has
already been written" (same logging defect as the Identity CI failure). Not used by the Web Home
(it reads Marketplace directly).

## SOCIAL-04 / SOCIAL-05 — Social Graph runtime

Backend: PR #93 `54e49a9` Social Graph on the `graph` runtime (new `social_graph_db`, Neo4j 5.26 with
a 256 MB heap, Neo4j projection through Kafka; suggestions call the Profile directory with the
viewer's own token — no service token involved).

- API check: `PUT /me/following/{id}` 200 → the Feed marks `followedAuthor` on that author's items and
  ranks them first; `DELETE` reverts both. Social Graph logged no error.
- Browser smoke `social-pr93-smoke.mjs graph` (accounts A learner, B published tutor, C tutor) in
  Chrome **PASS**: A→C and C→B follows projected to Neo4j and B suggested to A; People you may know
  on Home shows B's name, role, "1 mutual follow" and the `/tutors/{id}` link; Follow from the
  suggestion turns the card and B's feed posts to Following at once with no post moving; after a
  reload the Feed ranks B first and keeps Following; Unfollow from the post persists after reload;
  My Network shows the suggestions section and the follow lists as not available. Every follow the
  run made was undone.

## SOCIAL-07 — Notification and Messaging

Backend: PR #93 `54e49a9` Notification and Messaging jars on the `comms` runtime (Kafka off,
Firebase off; Notification reuses the existing local `notification_db` of 2026-11-30, Messaging a
new `messaging_db`). **Note:** the existing Notification database and the new Feed database both
listen on `127.0.0.1:55439`; run `comms` and `feed` one at a time (no container was recreated).

- Identity tokens (`typ: at+jwt`): `GET /notifications` and `/notifications/unread-count` 200 (the
  local inbox from 2026-11-30, 4 unread), 401 without a token; Messaging `GET /conversations` 200,
  `POST /chat-token` **503 DEPENDENCY_UNAVAILABLE "Chat is not configured"** (no Firebase, BE-033).
- **Opened in the Web:** Notifications page lists the inbox (unread marker, time, "View request" that
  marks the item read and opens the request, "Mark all as read", Load more) and the navbar shows the
  real unread count (once a minute, stopped when the service is unreachable). When the service is
  not reachable the page says "Notifications are not available right now". **Messaging stays
  Blocked** (BE-033): its page and navbar are unchanged; the local edge does not route it.

**Checks:** eslint clean; Vitest `unavailable-features` 8 passed (no sample inbox before the answer;
inbox rendering from a seeded answer). Smoke `comms` **PASS** (4 items listed, badge "4 unread
notifications"; read-only, nothing marked as read) and `comms-down` **PASS** (page says not
available, no badge).

## Wrap-up (2026-12-03)

- Commits on `integration/fe-social-pr93` (local, not pushed): `db62381` SOCIAL-00, `f741d7f`
  SOCIAL-01..03, `a079445` SOCIAL-06 (+04/05 FE), `0e0a7a4` SOCIAL-04/05 runtime, `773da84` SOCIAL-07.
- Final version: eslint clean; `vite build` passed; **full Vitest 940 passed, 9 skipped, 0 failed**
  (the skipped files are browser tests that need `CHROME_BIN`).
- Browser smokes (Chrome, smoke accounts only, everything created was removed or undone):
  `content`, `feed`, `fallback`, `graph`, `comms`, `comms-down` — all PASS. Not run: Safari (remote
  automation disabled); the full Selenium regression.
- Kept: Learner/Tutor modes, Marketplace, Profile (FIX-16), Admin, ProfileLink, layout (FIX-15);
  posts with an image; one Social Feed data layer.

## SOCIAL-08 — Notification and Messaging on real services (2026-12-04)

Runtime `comms-feat` + `messaging-cloud` (local launcher): Kafka, Marketplace `feat` `dbfd8ee3`
(events on), Notification `feat` `70e86834`, Messaging `feat` `e464beb0` on Firebase project
`tutornet-dev` (service account kept outside the repo, mode 600; Web config in the git-ignored
`.env.development.local`). The deployed Firestore rules are byte-identical to `e464beb0`'s
(server-written messages), which is the contract this FE uses.

| Check | Result |
|---|---|
| Learner request → tutor offer → `OFFER_RECEIVED`; accept → `OFFER_ACCEPTED`; chat → `NEW_MESSAGE` | PASS (API, real events through Kafka) |
| JWT: 401 without token; another user's notification 404 | PASS |
| List, unread count, mark one read, mark all read, View request | PASS (`notification-smoke.mjs`) |
| Polling: badge and list update without reload | PASS (6 s, 10 s interval) |
| Conversation open (same id for both members), chat token, send 201 / same id 200, unmatched 403, non-member 403 | PASS (API) |
| Two independent accounts: live delivery both ways (~0.4–0.8 s), offline pending → sent once, failed send → Retry → once, logout clears chat | PASS (`messaging-realtime-smoke.mjs`) |

Findings (no Backend source changed):
- **Launcher fix:** an empty `FIRESTORE_EMULATOR_HOST=` made the Firestore SDK target an emulator at
  `""` (every room creation 503 "Could not create the chat room"); the variable is now unset.
- **BE-040 (proposed):** `FirestoreChatStore` swallows the cause of Firestore failures, and the
  logstash appender fails with "The name 'requestId' has already been written", so the error is
  invisible. The first room creation after start can exceed the 10 s timeout (503) on a cold JVM.
- **BACKEND_CONTRACT_GAP / BE-041 — open, must be agreed before merge:** `origin/feat/messaging-service`
  `c796e571` removes `POST /conversations/{id}/messages`; clients would write to Firestore directly
  and call `POST .../messages/{messageId}/notify`. Not deployed (rules on `tutornet-dev` are still
  the server-written ones) and not adopted by this FE.
- **Decision (2026-12-04): local baseline = REST send.** Messaging `e464beb0` + the Firestore rules
  deployed on `tutornet-dev` are the verified E2E baseline. No direct Firestore writes, no Backend
  change, no rules deployment until BE-041 is settled by the FE and Backend owners.
- **Gateway:** `dev` has no Notification/Messaging routes; only the local edge exposes them.

## Open for the Backend owners

BE-033 (Messaging needs Firebase), BE-034 (matched partner profiles), BE-035 (follow state API),
BE-036 (Feed DLT and logging), BE-037 (PR #93 Gateway routes, Feed `V3` migration, service token),
BE-031 (Review/Search audience), and the PR #93 CI failures.

## Resume point

Nothing in progress. Next possible steps (need approval): push the branch and open a PR to the
merge target the Leader chooses after PR #86, or rebase on `dev` once PR #86 is merged.

## UI-11 — Navbar Quick Access (2026-12-04)

On screens ≥ 768 px, Messaging and Notifications in the navbar open a popover instead of changing page. Both popovers share one fixed anchor, the Shared Layout's right sidebar (`shared/ui/molecules/rightRailAnchor.js`). It takes the rendered rail's X and width when the page has one beside the center column; otherwise (two-column pages, Messaging) it uses the rail's standard position from the same grid formula, so it never covers the three-column center and adds no column. It sits at the rail's top below the navbar, with natural height capped by the viewport; long lists scroll inside. Below 768 px they open the full pages as before. Only one header popup is open at a time (Messaging, Notifications or the Me menu). It closes on an outside click, on ESC (focus goes back to the button) or when its button is pressed again. The full pages are unchanged.

- **Notifications:** uses `useNotificationList` with the same cache and 10 s poll as the page. Shows All/Unread, Mark all as read, and Mark as read for rows without a link. Opening a row marks it read and follows its request or chat link. Also has the expand icon and See all notifications.
- **Messaging:** uses `useConversations`. Each row reads its last message with the same Firestore query as the page list (`limit 1`), and only while the popover is open. There is no extra `useConversationsLive`. Search matches the peer name, with or without diacritics. A row opens `/messaging?c=…`. Also has the expand icon and See all messages. No unread count, because the contract has none.
- **Verified:** `e2e/selenium/smoke/quick-access-smoke.mjs` on the real Notification and Messaging services (tutornet-dev) PASS. With the page and the popover both open: 2 list reads in 21 s, so no duplicate poll. Targeted unit tests are in `tests/quick-access.test.jsx`.

## FIX-24 — Offer-to-Chat (2026-12-04)

**FE (done):**

- When the learner accepts an offer, the FE calls `POST /api/v1/conversations` (get-or-create; Messaging asks Marketplace whether the two are matched). Both sides then have the conversation. A failure here does not block the accept, and the Message button creates the conversation again.
- The Matched card shows Message Tutor (learner side) and Message Learner (tutor side). Both open that same conversation. Pending, rejected or cancelled offers create nothing.
- Verified on the real stack (Marketplace `dbfd8ee3`, Messaging `e464beb0`, tutornet-dev):
  - Accept was clicked in the UI.
  - Both accounts list the same conversation without clicking Message.
  - Message Tutor and Message Learner open that conversation.

**BACKEND_CONTRACT_GAP (BE-043): the offer message as the tutor's first chat message.**

- **Required FE behavior:** on accept, the accepted offer's `message` appears in the conversation as a message from the tutor, live for both sides, once per offer.
- **Existing API behavior:**
  - `POST /api/v1/conversations/{id}/messages` takes `{messageId, text}` and always stores the caller (JWT subject) as `senderId`.
  - Messaging consumes no Marketplace events.
  - `OFFER_ACCEPTED` already carries the opportunity, the offer and the relationship.
  - So the learner's client cannot write a tutor message, and must not.
  - The tutor's client could send it later, but only when the tutor is online, and not at accept time.
- **Missing contract:** a server-side "offer accepted → chat" step.
- **Proposed BE change:**
  - Messaging consumes `marketplace.offer.accepted` (Inbox, idempotent on `offerId`).
  - It does a get-or-create of the conversation for `{learnerUserId, tutorUserId}`.
  - It writes the offer's `message` with `senderId = tutorUserId`, `messageId = UUIDv5(offerId)`, `sentAt = acceptedAt`, and `kind: OFFER` (optional, for a "From the offer" label).
  - It emits the usual `MESSAGE_SENT`.
  - It writes nothing for pending, rejected or cancelled offers.
  - The FE needs no change: the message arrives through the existing Firestore listener.

### Tutoring Offer Context in Messaging (instead of BE-043 for now)

BE-043 stays open: no message is created and nothing is written to Firestore. Above the messages, the chat shows the matched requests between its two members, read from real Marketplace data:

- **Which requests:** `GET /api/v1/learning-relationships/mine` returns only the caller's relationships. The FE keeps those with this conversation's peer, newest first; several matched requests between the same two people are all shown.
- **Request title:** `GET /api/v1/opportunities/{id}`. Each entry also shows the "Matched" status with its date, and a View Request link.
- **Original offer message:** the entry's own `acceptedOfferId`, never another offer of the same request.
  - The learner reads it from `GET /opportunities/{id}/offers` (owner only).
  - The tutor reads it from `GET /offers/mine`.
- **Verified on the real stack:**
  - Setup: one learner and one tutor with two matched requests and one pending offer.
  - Both sides see the 2 matched requests, each with its own offer text; the pending one is hidden.
  - 0 chat messages were created, and View Request opens `/opportunity/{id}`.
