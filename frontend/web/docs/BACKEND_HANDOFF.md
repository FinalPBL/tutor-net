> **UI-09 freeze — 2026-12-04.** Current FE source is `integration/fe-social-pr93` in
> `tutor-net-fe-social`, not the old delivery branch below. Read [UI_FREEZE.md](UI_FREEZE.md)
> and [CLAUDE_CODE_HANDOFF.md](CLAUDE_CODE_HANDOFF.md) first. The historical Backend table
> below is retained as evidence; no Backend runtime, branch merge or integration was reverified
> by the UI Wave. Service-dependent features remain NOT VERIFIED or contract-blocked as listed.

# Backend handoff — work the frontend is waiting for

Prepared 2026-12-01 (token and Become a Tutor items, and the feature-branch table, updated 2026-12-03) from [BACKEND_ISSUES.md](BACKEND_ISSUES.md) (details and evidence there) and
the integration status. The FE has integrated every API the backend currently offers; each item
below unblocks a screen that is still mock, disabled or limited. Ordered by product impact.

## Fixes waiting on feature branches (checked 2026-12-03, after `git fetch`)

Found by reading the remote branches; **none is merged into `dev` or run locally**, so the issues
stay open and the FE has not integrated the new contracts (the local stack runs `6129ae1` builds).

| Branch @ commit | Fixes | Status | FE follow-up once merged and rebuilt locally |
|---|---|---|---|
| `feat/marketplace-service` `f18fd46` | BE-023: opportunity created/updated events | Fixed on feature branch | Search/Feed projections (with BE-027/BE-031) |
| `feat/marketplace-service` `f9a66db` | BE-024 (part): `subjectId`/`gradeId` filters, `X-Total-Count`/`X-Has-Next`, relationship `opportunityId`, limits (description ≤ 2000 and optional, requirements ≤ 1000, offer message ≤ 1000), OFFLINE needs province | Fixed on feature branch | Wave 1: server-side Find Requests filters and paging; request link on My Learning/My Teaching; align form limits |
| `feat/marketplace-service` `2656c93` | BE-032: Skill call outside the transaction and row lock | Fixed on feature branch | none |
| `feat/skill-service` `bccbebb` | BE-025 (part): starter catalog seed with stable ids | Fixed on feature branch | Local runbook: no manual catalog setup |
| `feat/messaging-service` `335a39a` | BE-027 for Messaging | Fixed on feature branch | Wave 2, also needs Firebase (BE-033) |
| `feat/notification-service` `c21f13d` | BE-027 for Notification | Fixed on feature branch | Wave 2: inbox, unread count, read / read-all |
| `feat/social-graph-service` `5ce4978` | accepts `at+jwt` | Not merged | Wave 3: My Network, follow |
| `feat/review-reputation-service` `5a52dcd` | — (still rejects `at+jwt`, no audience check: BE-027, BE-031) | Open | Wave 3 after the fix |
| `fix/identity-v2` `2d18370` | throttling, rate limits, email change (no BE-012) | Not merged | Re-check the email-change flow (BE-028) |

## P0 — blocks whole features

| # | Task | Owner | Unblocks | Ref |
|---|---|---|---|---|
| 1 | Accept Identity access tokens (`typ: at+jwt`): `validateType(false)` + explicit type check, as in Marketplace; Review and Search must also add the audience check (BE-031). Messaging and Notification: fixed on feature branches, **merge needed** | Notification, Review, Messaging, Search | Notification bell/inbox (FE patch ready), Messaging, Reviews/ratings, Search, Review moderation in Admin | BE-027 |
| 2 | Make Profile start at `dev` HEAD (`ObjectStorage`: one constructor or `@Autowired`) | Profile | Running Profile from `dev` (local runs use `332b60d^`) | BE-021 |
| 3 | Become a Tutor: tutor application API and a TUTOR activation rule the team chooses (self-activation after a complete profile, or Admin approval). TUTOR role ≠ Verified Tutor badge | Identity (+ Profile) | "Become a Tutor" (FE shows "not available yet" since FIX-12); today only an admin can grant TUTOR | BE-012 — [API proposal](integration/identity-service.md#proposal-become-a-tutor-api-be-012) |
| 4 | Publish opportunity created/updated/closed events — fixed on `feat/marketplace-service`, **merge needed** | Marketplace (+ Feed, Search) | Feed service on Home, request search | BE-023 |
| 5 | Merge Social Graph into `dev` (and apply item 1 if it has the same decoder) | Social Graph | My Network, Follow/Unfollow, People you may know, Feed ranking | INTEGRATION_STATUS #04 |
| 6 | Instantiate Scheduling service and contract | Scheduling | Tutor availability, schedules, learning sessions | INTEGRATION_STATUS #07 |
| 7 | Instantiate Subscription/Entitlement service and contract (quota rules: SRS BR-12) | Subscription | Plans, entitlements, quota on the Upgrade page | INTEGRATION_STATUS #11 |

## P1 — contract gaps that limit integrated screens

| # | Task | Owner | Effect today | Ref |
|---|---|---|---|---|
| 8 | Add `headline`, `achievements`, `availability` to the tutor profile; learner `phone`, `learningGoal`, interests | Profile | Fields hidden or shown as "Not supported yet" | BE-013 |
| 9 | Marketplace list filters (subject, grade, mode, fee) and page metadata; missing request fields | Marketplace | Find Requests filters run client-side on loaded pages only; budget filter unavailable | BE-024 |
| 10 | Enforce Skill validation in every profile; publish catalog ids the FE can rely on | Marketplace + Skill | Invalid subject/grade ids accepted outside production | BE-025 |
| 11 | Separate email-change link URL (or purpose marker) | Identity | FE workaround on `/verify-email` (not a contract solution) | BE-028 |
| 12 | Admin APIs: partial/role/status user search, totals on Profile admin lists, audit-log read, skill-relationship delete; permissions in the token (or an endpoint) for delegated admins | Identity, Profile, Skill | Exact-email search only; Previous/Next paging; no audit view; dashboard is ADMIN-only | integration/admin-dashboard.md |
| 13 | Plausibility rules for names, education values and years; one meaning for "profile complete" | Profile | Unrealistic values accepted | BE-020 |
| 14 | Provisioning backfill for accounts created before Profile | Identity + Profile | Older accounts have no profile | BE-010 |
| 15 | Google client ID for the web app (config decision) | Identity / Ops | "Continue with Google" does nothing; account linking not offered | identity-service.md |

## P1 — tokens and sessions (Auth & Role audit, 2026-12-03)

Verified on the local stack: registration always grants LEARNER (a `roles` field in the payload is
ignored), login requires a verified email, tokens are RS256 `at+jwt` with `iss`, `aud`, `sub`,
`roles`, `sid`, `auth_version` and a 10-minute lifetime, forged tokens get `401`, learners get `403`
on Tutor and Admin APIs, refresh tokens rotate and a reused one revokes the whole session family.
The items below are decisions or fixes for the Backend; the FE does not change token policy.

| # | Task | Owner | Effect today | Ref |
|---|---|---|---|---|
| T1 | Decide how long a logged-out or revoked access token may still work (accept + ADR, shorter TTL, or session / `auth_version` check for sensitive calls) | Identity + resource services | Marketplace and Skill accept the old token for up to 10 min after logout or role revocation | BE-029 |
| T2 | On a role **grant**, let the next refresh return the new roles instead of revoking every session | Identity | A new tutor is signed out everywhere; the FE now explains the ended session on `/login` | BE-030 |
| T3 | Audience check in Review and Search (with item 1) | Review, Search | Tokens for any audience of the issuer would be accepted once BE-027 is fixed | BE-031 |

FE side (FIX-12, done): Learner mode by default, mode remembered per account, Tutor mode only with
TUTOR in the token, cross-tab refresh serialised with the Web Locks API (rotation and reuse
detection unchanged), session-ended notice on `/login`, honest Become a Tutor page.

## P2 — environment, security hardening, ops

| # | Task | Owner | Ref |
|---|---|---|---|
| 16 | Runtime-verify Gateway routes for `/users/me` and Profile paths; local Gateway runtime | API Gateway | BE-019, BE-007 |
| 17 | Route ownership registry for shared paths (`/api/v1/tutors/**`, client logs) | API Gateway | BE-011 |
| 18 | `run-local.sh` profiles that pass the Kafka SASL check; one runbook for Identity + Kafka + Profile + Marketplace (non-PowerShell) | Identity, Profile, Marketplace | BE-022, BE-009, BE-026, BE-014 |
| 19 | Replace the unavailable `minio/minio` compose image; seed more than one location | Profile | BE-015, BE-016 |
| 20 | HttpOnly cookie session option; local CORS for direct mode; verification link target in local config | Identity | BE-005, BE-006, BE-008 |
| 21 | Register should not reveal account state (201 vs 409) | Identity | BE-004 |
| 22 | Avatar/certificate links served without the extra authenticated hop (or documented) | Profile | BE-018 |
| 23 | Investigate intermittent ~30 s login latency | Identity | BE-017 |

When an item lands on `dev`, tell the FE: each has a known FE follow-up (for item 1 the
Notification UI patch is in `docs/integration/patches/`).
