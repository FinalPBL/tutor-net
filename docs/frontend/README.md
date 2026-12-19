# TutorNET Frontend Engineering Documentation

## 1. Purpose

This directory is the authoritative architecture and engineering documentation
for TutorNET frontend applications.

TutorNET currently has two frontend clients:

- `frontend/web/` — Web application
- `frontend/app/` — Mobile application

The purpose of these documents is to ensure that humans and AI coding agents
implement frontend features using the same architectural boundaries,
responsibility rules, dependency direction, API contract discipline,
and testing expectations.

These documents are not optional style suggestions.

They define the intended frontend architecture of TutorNET.

---

## 2. Frontend Applications

TutorNET frontend source is organized as:

```text
frontend/
├── AGENTS.md
│
├── web/
│   ├── AGENTS.md
│   ├── README.md
│   └── ...
│
└── app/
    ├── AGENTS.md
    ├── README.md
    └── ...
````

The two applications solve different presentation problems and therefore do
not use identical internal architectures.

### Web

The Web application uses:

```text
responsibility-based application structure
+
Atomic Design for reusable UI composition
```

Atomic Design is NOT the complete Web application architecture.

It is used specifically for UI composition and reusable visual components.

Business-feature organization, API access, routing, state management,
and application orchestration are governed separately.

See:

```text
docs/frontend/web-architecture.md
```

---

### Mobile App

The Mobile application uses:

```text
feature-first organization
+
MVVM for presentation
+
Use Case / Domain boundary
+
Repository Pattern
+
Data Source abstraction
```

MVVM is NOT interpreted as:

```text
View
ViewModel
Model
```

with all application logic placed into the ViewModel.

ViewModels are presentation-state orchestrators.

Domain rules, persistence, networking, DTO mapping, and repository
implementations belong to their own responsibilities.

See:

```text
docs/frontend/app-architecture.md
```

---

## 3. Frontend / Backend Boundary

The most important cross-system rule is:

> Frontend work does not grant permission to modify backend implementation.

During a frontend task, the following backend areas are read-only unless the
task explicitly authorizes backend changes:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
backend-owned migrations
backend-owned configuration
```

Frontend code may inspect backend contracts and documentation in order to
understand the published API.

It must not silently modify backend behavior to make frontend implementation
easier.

Examples of forbidden behavior include:

```text
Web feature needs another response field
        ↓
AI edits backend DTO automatically
        ✗ FORBIDDEN
```

```text
App cannot render a screen using the current endpoint
        ↓
AI changes backend controller
        ✗ FORBIDDEN
```

```text
Frontend wants a different enum value
        ↓
AI modifies backend domain model
        ✗ FORBIDDEN
```

If the frontend requires behavior that the published backend contract does not
provide, the frontend implementation must report a:

```text
BACKEND_CONTRACT_GAP
```

instead of modifying backend code.

See:

```text
docs/frontend/frontend-backend-boundary.md
```

---

## 4. Contract-Driven Integration

Frontend applications consume backend capabilities through explicit contracts.

Conceptually:

```text
Backend Service
      ↓
Published API Contract
      ↓
API Client / Data Layer
      ↓
Frontend Domain / Feature
      ↓
Presentation
```

Frontend must not invent backend behavior.

Frontend must not assume undocumented fields exist.

Frontend must not construct arbitrary request or response contracts based only
on UI convenience.

When available, API and integration contracts should be sourced from:

```text
contracts/openapi/
contracts/events/
```

or authoritative service documentation.

---

## 5. Ownership Model

The repository has distinct ownership boundaries.

```text
frontend/**
    Frontend implementation

docs/frontend/**
    Frontend architecture documentation

contracts/**
    Shared communication contracts

services/**
    Backend business services

gateway/**
    Edge/API gateway

infrastructure/**
    Deployment and runtime infrastructure

spring-backend-microservice-template/**
    Golden backend service template
```

A frontend task normally owns:

```text
frontend/**
docs/frontend/**
```

A contract may only be modified when the task explicitly includes a contract
change and the owning backend/API decision has been approved.

---

## 6. Architecture Is Based on Responsibility

Folder placement must follow responsibility.

Do not choose a folder because:

```text
"there is already a similar-looking file there"
```

or:

```text
"it is easier to import from there"
```

Before creating a new file, determine:

```text
What responsibility does this code own?
```

Then place it in the corresponding architectural layer or feature.

---

## 7. Search Before Create

Before creating any new abstraction, search the relevant frontend application.

Examples:

```text
Need Button
    ↓
search existing UI components

Need HTTP client
    ↓
search API infrastructure

Need authentication state
    ↓
search authentication feature/core

Need formatter
    ↓
search existing utilities

Need ViewModel
    ↓
search the owning feature

Need repository
    ↓
search domain contract and data implementation
```

The required decision order is:

```text
REUSE
    ↓
EXTEND
    ↓
COMPOSE
    ↓
REPLACE_WITH_JUSTIFICATION
    ↓
CREATE
```

`CREATE` is the last option.

---

## 8. Do Not Create Generic Abstractions Prematurely

Frontend architecture must not become a dumping ground for generic abstractions.

Do not create patterns such as:

```text
BasePage
BaseViewModel
BaseRepository
GenericApiService<T>
GenericCrudHook<T>
GenericFeature<T>
UniversalForm
CommonManager
AppUtils
HelperEverything
```

unless there is demonstrated repeated behavior and a clear architectural
contract.

Similar-looking code is not automatically the same abstraction.

Prefer explicit feature behavior over speculative reuse.

---

## 9. Web Architectural Direction

The Web application separates application responsibilities from reusable UI.

Conceptually:

```text
app
 ↓
pages
 ↓
features
 ↓
entities
 ↓
shared
```

Reusable visual composition follows Atomic Design:

```text
atoms
 ↓
molecules
 ↓
organisms
 ↓
templates
 ↓
pages
```

These are related concepts but are not the same hierarchy.

For example:

```text
Button
```

may be an Atomic Design atom.

But:

```text
Login Feature
```

is not an atom, molecule, or organism.

It is application functionality.

This distinction is mandatory.

See:

```text
docs/frontend/web-architecture.md
```

---

## 10. Mobile Architectural Direction

The Mobile application uses feature ownership.

Conceptually:

```text
feature/
└── profile/
    ├── presentation/
    ├── domain/
    └── data/
```

Runtime dependency flow:

```text
UI
 ↓
ViewModel
 ↓
Use Case
 ↓
Repository Contract
 ↓
Repository Implementation
 ↓
Remote / Local Data Source
```

State flows back toward presentation:

```text
Data Source
 ↓
Repository
 ↓
Use Case
 ↓
ViewModel
 ↓
UI State
 ↓
UI
```

Domain code must remain independent of:

```text
Compose
Activity
Fragment
Retrofit
Room
HTTP DTOs
Android persistence details
```

See:

```text
docs/frontend/app-architecture.md
```

---

## 11. API Access Rule

UI components must not own raw network communication.

Forbidden:

```text
Button
 ↓
fetch / axios / Retrofit
```

```text
Compose Screen
 ↓
Retrofit service
```

```text
Page component
 ↓
raw HTTP endpoint
```

Required architecture:

Web:

```text
Page / Feature
 ↓
Application/API abstraction
 ↓
HTTP client
 ↓
Backend contract
```

Mobile:

```text
UI
 ↓
ViewModel
 ↓
UseCase
 ↓
Repository
 ↓
Remote Data Source
 ↓
Backend contract
```

This prevents transport details from leaking throughout the user interface.

---

## 12. Backend DTOs Are Not Automatically Frontend Models

A backend response shape exists for communication.

It does not automatically become the internal model used throughout the
frontend application.

Where necessary, transform external models at the boundary.

Example:

```text
Backend DTO
 ↓
mapper
 ↓
Frontend domain/view model
 ↓
UI
```

This prevents API evolution from coupling every component directly to transport
representation.

Do not add mapping layers mechanically when no transformation is needed.

Use them when they protect a meaningful boundary.

---

## 13. State Ownership

State must have a clear owner.

Do not put state into a global store merely because multiple files need it.

Use the smallest valid scope.

Examples:

```text
input focus
modal visibility
temporary form text
```

usually belong to local presentation state.

Examples such as:

```text
authenticated user
server-backed profile state
shared session state
```

may require broader ownership depending on the application architecture.

Server state must not be copied into multiple unrelated state systems without
a demonstrated need.

---

## 14. Security

Frontend code is not a trusted security boundary.

Never rely on frontend checks as authoritative authorization.

For example:

```text
hide "Delete" button
```

is a UX decision.

It is not a replacement for backend authorization.

Frontend must also never contain:

```text
database credentials
private signing keys
server secrets
service credentials
administrative tokens
```

Public client configuration must be treated separately from server-side
secrets.

---

## 15. Error Handling

Frontend must distinguish at least conceptually between:

```text
transport failure
authentication failure
authorization failure
validation failure
business rejection
unexpected server failure
client-side validation
```

Do not convert every failure into:

```text
"Something went wrong"
```

at the architecture layer.

The UI may present simplified messages, but the application should preserve
enough structured information to make correct decisions.

When the backend uses a structured error contract such as Problem Details,
frontend integration should consume that contract deliberately rather than
parsing arbitrary error strings.

---

## 16. Loading and Empty States

Every remote-data feature should consciously consider:

```text
initial
loading
success
empty
error
refreshing
```

Not every screen requires six explicit classes or objects.

The rule is conceptual:

The UI must have deterministic behavior for relevant states instead of relying
on null values and incidental rendering.

---

## 17. Testing Philosophy

Tests should protect architectural and behavioral contracts.

Frontend tests should prioritize:

```text
business-relevant UI behavior
state transitions
ViewModel behavior
feature behavior
mapping
API boundary behavior
critical navigation
reusable UI behavior
```

Avoid tests whose only purpose is to reproduce implementation details.

Architecture rules should be automated where practical.

See:

```text
docs/frontend/frontend-testing.md
```

---

## 18. Coding Conventions

Code should optimize for:

```text
readability
explicit ownership
small responsibility
predictable dependency direction
testability
safe change
```

Avoid clever abstractions that reduce line count while increasing hidden
behavior.

See:

```text
docs/frontend/coding-conventions.md
```

---

## 19. Documentation Hierarchy

Frontend governance is intentionally split between AI-operational rules and
human architecture documentation.

```text
AGENTS.md
```

contains concise mandatory rules for coding agents.

```text
docs/frontend/
```

contains detailed architecture rationale, examples, boundaries, and design
guidance.

Expected hierarchy:

```text
TutorNET root AGENTS.md
        ↓
frontend/AGENTS.md
        ↓
frontend/web/AGENTS.md
or
frontend/app/AGENTS.md
        ↓
docs/frontend/*
```

More specific rules apply to more specific directories.

A local architecture rule must not weaken a workspace-level safety boundary.

For example:

```text
frontend/web/AGENTS.md
```

cannot grant permission to modify:

```text
services/**
```

during a frontend-only task if the root governance forbids it.

---

## 20. Frontend Documentation Map

Use the following documents:

```text
docs/frontend/README.md
```

Entry point and overall frontend engineering model.

```text
docs/frontend/frontend-backend-boundary.md
```

Defines ownership boundaries between frontend and backend, contract-gap
handling, and rules preventing frontend tasks from silently modifying backend
implementation.

```text
docs/frontend/web-architecture.md
```

Defines Web architecture, responsibility layers, Atomic Design scope,
dependency direction, component placement, state, and API access rules.

```text
docs/frontend/app-architecture.md
```

Defines Mobile architecture using feature-first organization, MVVM,
Use Cases, Repository Pattern, Data Sources, state flow, and dependency rules.

```text
docs/frontend/coding-conventions.md
```

Defines naming, file responsibility, reuse policy, imports, error handling,
model boundaries, and common implementation rules.

```text
docs/frontend/frontend-testing.md
```

Defines unit, component, ViewModel, integration, contract, and architecture
testing expectations.

---

## 21. Rule for Architecture Changes

The structures in these documents are architecture decisions.

Do not change them incidentally while implementing a feature.

If a feature appears to require an architecture change:

```text
feature requirement
      ↓
existing architecture cannot support it cleanly
      ↓
document architectural problem
      ↓
evaluate alternatives
      ↓
approve architecture change
      ↓
update documentation
      ↓
implement
```

Do not reverse this process.

Implementation must not silently redefine architecture.

---

## 22. Primary Engineering Principle

The frontend architecture should make the correct implementation location
predictable.

A developer or AI agent should be able to answer:

```text
Where does this code belong?

Who owns this state?

Who is allowed to call the backend?

Which layer owns this business decision?

Can this component depend on that module?

Does this change require a backend contract decision?
```

without inventing a new architecture for every feature.

The purpose of these rules is not to create more folders.

The purpose is to preserve responsibility boundaries as TutorNET grows.

## Feature integration notes

- [Learner applicant Save/Star](marketplace-applicant-stars.md) documents the request-scoped Marketplace contract, Web behavior, and Gateway route dependency.

