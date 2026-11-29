# TutorNET Web Architecture

## Architectural model

Web uses:

- responsibility-based application structure
- Atomic Design for reusable UI composition

Atomic Design MUST NOT be used as the entire application architecture.

## Atomic Design

atoms/
Small primitive UI elements.

Examples:
- Button
- Input
- Icon
- Avatar
- Badge

Atoms must not contain business orchestration.

molecules/
Small combinations of atoms.

Examples:
- SearchInput
- FormField
- TutorRating
- UserSummary

organisms/
Larger reusable UI sections.

Examples:
- Navbar
- TutorCard
- ProfileHeader
- SearchFilterPanel

templates/
Layout composition without route-specific business orchestration.

Examples:
- AuthLayout
- DashboardLayout
- SearchResultsLayout

pages/
Route-level composition.

Pages may compose features and UI components but should not implement raw
network access directly.

## Dependency direction

pages
↓
features
↓
entities
↓
shared

Higher layers may depend on lower layers.

Lower layers MUST NOT depend on higher layers.

Forbidden examples:

shared -> feature
atom -> page
entity -> page
API client -> UI component

## API Rule

Components MUST NOT call HTTP clients directly.

Forbidden:

Button -> fetch()
Component -> axios()
Page -> raw REST request

Required:

Page
↓
Feature/use hook
↓
API abstraction
↓
HTTP client

## State Rule

Local presentation state stays local.

Remote/server state must use the selected server-state abstraction.

Do not duplicate backend state into global frontend state without reason.

## Backend boundary

Backend directories are READ-ONLY during Web tasks.

If API support is missing:

BACKEND_CONTRACT_GAP

Record the gap in `docs/BACKEND_ISSUES.md`. Do not modify Backend code.

## Integration rules

- One Backend Base URL: `VITE_API_URL` (see `.env.example`). Do not add another
  variable for the same purpose, and do not hard-code hosts.
- All HTTP goes through the shared client `src/shared/api/client.js`, using
  relative API paths (`/api/v1/...`).
- Map errors from the Problem Details `code` field, never from `detail` text.
- No mock authentication: login, registration, verification and sessions always use the
  real Identity Service. Do not add demo logins, demo credentials or simulated verification.
- Mocks of services that are not integrated yet are allowed only as local UI data. They
  must never create a session, a verification state or a role, and a real API failure must
  never fall back to a mock success.
- Profile (Learner) is integrated: personal/learner data, avatar, educations and locations
  come only from the Profile Service, and the email from Identity `GET /api/v1/users/me`,
  through `src/entities/profile` (cache keyed by user ID and reset on every session change).
  Never configure or assume a storage host for avatar links. Fields not in the contract stay disabled and are never saved.
- Never commit secrets or `.env.*.local` files. Only `.env.example` is tracked.

## Documentation map

| Document | Purpose |
|---|---|
| `docs/INTEGRATION_STATUS.md` | Integration progress across the 13 microservices |
| `docs/BACKEND_ISSUES.md` | Backend issues: ID, severity, evidence, owner, status |
| `docs/integration/<service>.md` | Per-service contract references, setup, rules, test results |
| `docs/integration/local-environment.md` | Local multi-service runbook (Identity + Kafka + Profile + local edge) |
| `docs/auth/*.md` | Auth and profile UI behaviour |
| `e2e/selenium/README.md` | Real-backend Selenium E2E |

Update these documents whenever integration state changes. Reuse them instead of creating new ones.
