# TutorNET Frontend Engineering Rules

## Scope

This directory contains all TutorNET client applications.

Current clients:

- frontend/web
- frontend/app

Frontend code consumes backend contracts.
Frontend code does not own backend behavior.

## Mandatory rules

1. SEARCH BEFORE CREATE
2. REUSE BEFORE CREATE
3. Do not duplicate API clients
4. Do not duplicate domain models unnecessarily
5. Do not hard-code backend URLs
6. Do not embed secrets in frontend source
7. Do not modify backend source from frontend tasks
8. Do not invent API response fields
9. Do not invent event/message schemas
10. Consume contracts from contracts/** or documented backend APIs

## Backend Contract Rule

Frontend must adapt to the published backend contract.

If the contract is insufficient:

BACKEND_CONTRACT_GAP

Do not silently modify backend implementation.

## Shared Frontend Responsibility

Code shared conceptually between web and app does NOT automatically belong
in a shared source library.

Do not create shared business libraries between web and app without an explicit
architecture decision.

Web and App may share:

- terminology
- API contracts
- design tokens
- UX specifications

They should not be coupled through arbitrary runtime source dependencies.