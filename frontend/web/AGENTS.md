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