# TutorNET Web Architecture

## 1. Purpose

This document defines the architecture of the TutorNET Web application.

The Web application uses two complementary architectural ideas:

```text
responsibility-based application structure
+
Atomic Design for reusable UI composition
````

These two concepts must not be confused.

Atomic Design defines how reusable UI components are composed.

It does NOT define:

* application business features
* API integration
* authentication
* routing
* server-state handling
* domain/entity boundaries
* application orchestration

The Web application therefore uses explicit responsibility layers in addition to
Atomic Design.

---

## 2. Architectural Goals

The Web architecture must provide:

* predictable file placement
* clear dependency direction
* reusable UI composition
* isolated feature behavior
* controlled API access
* explicit state ownership
* low coupling between features
* backend contract discipline
* testable components
* safe evolution as the application grows

The architecture exists to answer:

```text
Where should this code go?

What may this module depend on?

Who owns this state?

Who may call the backend?

Is this UI or business-feature logic?

Should this component be reusable?

Is this an application feature or an Atomic Design component?
```

---

## 3. Canonical Application Structure

The intended conceptual structure is:

```text
frontend/web/
│
├── AGENTS.md
├── README.md
│
└── src/
    │
    ├── app/
    │   ├── bootstrap/
    │   ├── routing/
    │   ├── providers/
    │   ├── configuration/
    │   └── styles/
    │
    ├── pages/
    │   ├── home/
    │   ├── login/
    │   ├── profile/
    │   ├── tutor-search/
    │   └── ...
    │
    ├── features/
    │   ├── authentication/
    │   ├── tutor-search/
    │   ├── booking/
    │   ├── messaging/
    │   └── ...
    │
    ├── entities/
    │   ├── user/
    │   ├── tutor/
    │   ├── session/
    │   ├── message/
    │   └── ...
    │
    └── shared/
        ├── ui/
        │   ├── atoms/
        │   ├── molecules/
        │   ├── organisms/
        │   └── templates/
        │
        ├── api/
        ├── hooks/
        ├── lib/
        ├── config/
        ├── assets/
        └── types/
```

The exact framework-specific filenames may vary.

The responsibility boundaries must not.

---

## 4. Dependency Direction

The default dependency direction is:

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

More specifically:

```text
FROM       MAY DEPEND ON
-----------------------------------------
app        pages, features, entities, shared
pages      features, entities, shared
features   entities, shared
entities   shared
shared     shared only
```

Dependencies must not point upward.

Forbidden:

```text
shared -> feature
shared -> page
entity -> feature
entity -> page
feature A -> page B
atom -> page
API client -> UI component
```

The lower the layer, the more reusable and context-independent it should be.

---

## 5. `app/`

The `app/` layer owns application bootstrap and global composition.

Typical responsibilities:

```text
application startup
router initialization
global providers
theme initialization
global error boundary
dependency wiring
application-wide configuration
```

Example:

```text
src/app/
├── bootstrap/
├── routing/
├── providers/
├── configuration/
└── styles/
```

The `app/` layer may compose lower layers.

It should not become a dumping ground for feature logic.

Forbidden:

```text
app/
└── UserBookingBusinessRules.ts
```

if those rules belong to the booking feature.

---

## 6. `pages/`

A page represents route-level composition.

Examples:

```text
LoginPage
TutorSearchPage
TutorProfilePage
BookingPage
MessagesPage
```

A page may:

* compose features
* compose entities
* compose shared UI
* define page layout
* bind route parameters
* orchestrate route-level behavior

A page should not:

* perform raw HTTP requests
* contain reusable business rules
* own generic UI primitives
* directly access low-level storage
* duplicate feature logic

Conceptually:

```text
Route
 ↓
Page
 ↓
Feature(s)
 ↓
Entity / Shared
```

---

## 7. `features/`

A feature represents a user-facing capability or user action.

Examples:

```text
authentication
search-tutors
book-session
send-message
update-profile
submit-review
follow-user
```

A feature is not merely a visual component.

It normally owns behavior.

A feature may contain:

```text
feature/
├── api/
├── hooks/
├── model/
├── ui/
├── validation/
└── types/
```

depending on actual need.

Do not mechanically create all subfolders for every feature.

Create only the responsibilities required by that feature.

---

## 8. Feature Responsibility

A feature may own:

* use-case-oriented UI behavior
* form orchestration
* feature-local state
* feature-specific validation
* server mutation orchestration
* feature-level API calls through the API abstraction
* feature-specific UI composition

Example:

```text
features/booking/
├── api/
│   └── createBooking.ts
├── model/
│   └── bookingFormState.ts
├── hooks/
│   └── useCreateBooking.ts
└── ui/
    └── BookingForm.tsx
```

The feature should not own global infrastructure.

Forbidden:

```text
features/booking/
└── httpClient.ts
```

if a shared HTTP client already exists.

---

## 9. `entities/`

An entity represents a frontend concept reused across multiple features.

Examples:

```text
user
tutor
session
message
review
subscription
```

An entity may contain:

```text
model
types
mapper
selectors
small reusable entity-specific UI
```

Example:

```text
entities/tutor/
├── model/
│   ├── Tutor.ts
│   └── mapTutorDto.ts
├── ui/
│   ├── TutorAvatar.tsx
│   └── TutorRating.tsx
└── index.ts
```

Entities should remain reusable across features.

They must not depend on feature-specific behavior.

Forbidden:

```text
entities/tutor/
└── CreateBookingForTutor.ts
```

because booking is a feature.

---

## 10. `shared/`

The `shared/` layer contains technical or UI abstractions that are not owned by
a specific business feature.

Typical responsibilities:

```text
UI primitives
HTTP client
generic hooks
configuration
formatters
generic helpers
assets
generic types
technical infrastructure
```

Example:

```text
shared/
├── ui/
├── api/
├── hooks/
├── lib/
├── config/
├── assets/
└── types/
```

Shared code must not contain hidden feature behavior.

A module does not belong in `shared/` merely because two files use it.

---

## 11. Shared Is Not a Dumping Ground

Before placing code into `shared/`, ask:

```text
Is this truly independent of a specific feature or entity?
```

If not, keep it closer to its owner.

Forbidden examples:

```text
shared/
├── BookingManager.ts
├── TutorSearchRules.ts
├── ProfileUpdateService.ts
└── MessageBusinessLogic.ts
```

Those belong to features or entities.

---

# Atomic Design

## 12. Scope of Atomic Design

Atomic Design applies specifically to reusable visual composition.

The hierarchy is:

```text
Atom
 ↓
Molecule
 ↓
Organism
 ↓
Template
 ↓
Page
```

However, TutorNET does not force every component into an Atomic Design category.

Feature-specific components may remain inside their feature.

Atomic Design is used where reusable visual composition benefits from it.

---

## 13. Atoms

Atoms are the smallest reusable UI primitives.

Examples:

```text
Button
Input
Checkbox
Icon
Avatar
Badge
Spinner
Text
Divider
```

Atoms should:

* be presentation-focused
* be highly reusable
* avoid feature-specific behavior
* avoid direct API calls
* avoid global business state

Example location:

```text
shared/ui/atoms/Button/
shared/ui/atoms/Input/
shared/ui/atoms/Badge/
```

---

## 14. Atom Rules

An Atom MAY know:

```text
appearance
interaction callback
disabled state
loading visual state
accessibility props
```

An Atom MUST NOT know:

```text
how login works
how booking works
which endpoint to call
who the authenticated user is
which TutorNET service owns data
```

Bad:

```text
SubmitBookingButton
    ↓
POST /bookings
```

Better:

```text
Button
    ↓
onClick callback
```

The feature owns booking behavior.

---

## 15. Molecules

Molecules combine a small number of atoms into a reusable UI unit.

Examples:

```text
FormField
SearchInput
PasswordField
RatingDisplay
UserSummary
PriceDisplay
```

Example:

```text
SearchInput
├── Input
├── Icon
└── Button
```

Molecules may own small presentation interactions.

They should not orchestrate business use cases.

---

## 16. Organisms

Organisms are larger reusable UI sections.

Examples:

```text
Navbar
ProfileHeader
TutorCard
SearchFilterPanel
MessageComposer
SessionSummary
```

Organisms may combine:

* atoms
* molecules
* smaller reusable components

They may receive feature data and callbacks.

They should not become hidden application-service layers.

Bad:

```text
TutorCard
    ↓
fetch tutor
    ↓
book tutor
    ↓
process payment
```

Better:

```text
TutorCard
    ↓
props/data/callbacks supplied by feature/page
```

---

## 17. Templates

Templates define reusable page-level layout structures.

Examples:

```text
AuthLayout
DashboardLayout
ProfileLayout
SearchResultsLayout
MessagingLayout
```

Templates define:

* placement
* visual regions
* layout relationships

They should not own route-specific business behavior.

Example:

```text
DashboardLayout
├── Sidebar
├── Header
└── ContentSlot
```

The page decides what content goes into the slot.

---

## 18. Pages in Atomic Design

A page is the concrete application composition for a route.

Example:

```text
TutorProfilePage
```

may compose:

```text
ProfileLayout
TutorProfileFeature
ReviewList
BookingAction
```

The Page is not placed inside:

```text
shared/ui/pages/
```

TutorNET treats route-level pages as application concerns:

```text
src/pages/
```

because Pages depend on application features.

---

## 19. Atomic Design Dependency Rule

Visual composition normally flows:

```text
atoms
 ↓
molecules
 ↓
organisms
 ↓
templates
```

Do not reverse the direction.

Forbidden:

```text
atoms -> organisms
atoms -> pages
molecules -> page
shared template -> feature page
```

A lower-level UI component must not depend on higher-level application context.

---

## 20. Feature UI vs Atomic UI

This distinction is mandatory.

Example:

```text
Button
```

belongs to:

```text
shared/ui/atoms/
```

Example:

```text
TutorRating
```

may belong to:

```text
entities/tutor/ui/
```

because it represents a Tutor concept.

Example:

```text
BookingForm
```

belongs to:

```text
features/booking/ui/
```

because it implements booking behavior.

Example:

```text
TutorSearchPage
```

belongs to:

```text
pages/tutor-search/
```

Do not force:

```text
BookingForm
```

into `organisms/` merely because it visually looks complex.

Responsibility overrides visual size.

---

# API Architecture

## 21. Raw HTTP Access

Raw HTTP access must be centralized.

Components must not call:

```text
fetch()
axios()
XMLHttpRequest
```

directly unless that module is the designated HTTP infrastructure.

Forbidden:

```text
Page
 ↓
axios.get(...)
```

Forbidden:

```text
Button
 ↓
fetch(...)
```

Required:

```text
Page
 ↓
Feature hook/action
 ↓
Feature API abstraction
 ↓
Shared HTTP client
 ↓
Backend contract
```

---

## 22. Shared HTTP Client

The shared HTTP client may own:

```text
base URL
common headers
authentication token attachment
correlation/request headers
timeout behavior
response parsing
transport error normalization
```

Example:

```text
shared/api/httpClient.ts
```

It must not own business-specific endpoints.

Bad:

```text
shared/api/httpClient.ts
└── bookTutor()
```

Better:

```text
features/booking/api/createBooking.ts
```

using:

```text
shared/api/httpClient.ts
```

---

## 23. API Endpoint Ownership

Feature-specific endpoint calls belong near the feature.

Entity-oriented reads may belong near the entity when genuinely reusable.

Examples:

```text
features/authentication/api/login.ts
features/booking/api/createBooking.ts
entities/tutor/api/getTutor.ts
entities/session/api/getSession.ts
```

Do not centralize the entire application into:

```text
api.ts
```

or:

```text
services.ts
```

with hundreds of unrelated endpoints.

---

## 24. Backend Contract Rule

Frontend API code must follow published contracts.

Do not invent:

* fields
* endpoints
* pagination
* error codes
* request formats
* status semantics

If backend support is missing:

```text
BACKEND_CONTRACT_GAP
```

See:

```text
docs/frontend/frontend-backend-boundary.md
```

---

# State Management

## 25. State Ownership Principle

State must live at the smallest valid scope.

Do not put state into a global store by default.

Classify state before choosing storage.

Common categories:

```text
local UI state
feature state
server state
authentication/session state
URL/navigation state
persistent client state
```

Each category has different ownership.

---

## 26. Local UI State

Examples:

```text
dialog open/closed
input focus
temporary form value
accordion expanded
selected tab
```

Usually keep these local to the component or feature.

Do not make them global without a concrete need.

---

## 27. Server State

Data fetched from backend is server state.

Examples:

```text
tutor profile
search result
session list
review list
subscription information
```

Server state should use the selected server-state abstraction if the chosen Web
stack provides one.

Do not duplicate server state unnecessarily into:

```text
global state
component state
cache
another store
```

at the same time.

There must be one clear ownership model.

---

## 28. Global State

Global state is reserved for state that genuinely spans the application.

Examples may include:

```text
authenticated user context
theme
global notification state
application-level feature flags
```

Do not create global state merely because two components need the same data.

First evaluate:

```text
lifting state
feature ownership
server-state cache
URL state
```

---

## 29. URL as State

Search, filtering, sorting, pagination, and navigation-relevant state should be
considered for URL ownership when appropriate.

Example:

```text
/tutors?subject=math&page=2
```

may be preferable to hidden global state if the user should be able to:

* refresh the page
* bookmark it
* share the URL
* use browser navigation

Use architectural judgment.

---

# Models and Mapping

## 30. API DTO vs Frontend Model

Backend DTOs represent transport contracts.

Frontend models represent frontend needs.

They may be identical in simple cases.

They do not have to be.

Example:

```text
TutorResponseDto
    ↓
mapTutorDto()
    ↓
Tutor
```

Mapping is useful when:

* field names differ
* dates need normalization
* nested transport structures differ
* UI/domain representation is different
* API version changes should be isolated

Do not introduce mapping purely for ceremony.

---

## 31. Transport Types Must Not Leak Everywhere

Avoid importing API DTOs through every component.

Bad:

```text
TutorResponseDto
 ↓
Page
 ↓
Feature
 ↓
Component
 ↓
Atom
```

Preferred:

```text
API DTO
 ↓
boundary/mapping
 ↓
frontend model
 ↓
feature/UI
```

when the distinction is meaningful.

---

# Forms and Validation

## 32. Form Responsibility

Forms normally belong to the feature that owns the user action.

Example:

```text
features/update-profile/ui/ProfileForm
```

Form behavior may include:

```text
input state
frontend validation
submission state
mapping input to request
displaying validation errors
```

Do not place business-domain rules into generic form components.

---

## 33. Client Validation

Client validation exists for UX.

It does not replace backend validation.

Frontend may validate:

```text
required fields
basic format
simple local constraints
```

But backend remains authoritative.

Do not duplicate complex backend business rules unless there is a deliberate
shared specification.

---

# Error Handling

## 34. Error Categories

The Web application should preserve meaningful error categories.

Examples:

```text
network failure
timeout
401 authentication failure
403 authorization failure
404 not found
validation failure
business rejection
unexpected server error
```

Do not flatten every error at the infrastructure layer into:

```text
"Something went wrong"
```

The presentation layer may choose user-friendly messages.

The architecture must preserve enough information for correct behavior.

---

## 35. Problem Details

If the backend exposes a structured Problem Details contract, the Web client
should map it at the API boundary.

Do not let arbitrary backend response parsing spread across features.

Conceptually:

```text
HTTP response
 ↓
shared API error mapper
 ↓
structured frontend error
 ↓
feature
 ↓
UI
```

---

# Authentication

## 36. Authentication Responsibilities

Frontend may own:

```text
login UI
logout UI
token/session client handling
protected-route behavior
session expiration UX
```

Frontend does not own authoritative authorization.

The backend remains responsible for:

```text
authentication validation
authorization
permission enforcement
business access control
```

Hiding a button is not security enforcement.

---

## 37. Authentication Infrastructure

Authentication infrastructure should be centralized.

Do not let every feature implement:

```text
read token
attach token
refresh token
handle 401
```

independently.

These concerns belong to shared application/API infrastructure.

Feature code should consume authenticated behavior rather than reimplement it.

---

# Routing

## 38. Routing Ownership

Global routing configuration belongs to:

```text
app/routing/
```

Pages own route-level UI.

Features should not silently register global routes from arbitrary locations.

Routing dependencies should remain predictable.

---

## 39. Route Guards

Route guards may improve UX and navigation behavior.

They do not replace backend authorization.

Example:

```text
requires authenticated session
```

may prevent a page from rendering.

The backend must still enforce access to protected data.

---

# Configuration

## 40. Configuration Rules

Environment-dependent values belong in configuration.

Do not hard-code:

```text
API base URL
WebSocket URL
environment flags
production endpoints
```

inside components or features.

Example conceptual location:

```text
shared/config/
```

Configuration must distinguish:

```text
public client configuration
```

from:

```text
server secrets
```

Frontend source must never contain server secrets.

---

# Component Placement Rules

## 41. Placement Decision Tree

When creating a component, ask:

```text
1. Is it route-level?
   YES -> pages/

2. Does it implement a user capability/action?
   YES -> features/

3. Does it represent a reusable business entity?
   YES -> entities/

4. Is it generic reusable UI?
   YES -> shared/ui/

5. Is it generic technical infrastructure?
   YES -> shared/
```

Do not choose placement based only on component size.

---

## 42. Example Placements

```text
Button
→ shared/ui/atoms/Button

SearchInput
→ shared/ui/molecules/SearchInput

Navbar
→ shared/ui/organisms/Navbar

DashboardLayout
→ shared/ui/templates/DashboardLayout

TutorRating
→ entities/tutor/ui/TutorRating

TutorCard
→ entities/tutor/ui/TutorCard
   OR feature UI if it owns feature-specific behavior

BookingForm
→ features/booking/ui/BookingForm

TutorSearchPage
→ pages/tutor-search/TutorSearchPage
```

Responsibility decides placement.

---

# Import Discipline

## 43. Public Module Boundary

Where practical, expose intentional module APIs.

Example:

```text
features/booking/index.ts
```

may expose:

```text
BookingForm
useCreateBooking
```

while internal implementation remains private.

Avoid arbitrary deep imports such as:

```text
features/booking/internal/private/foo/bar
```

from unrelated modules.

---

## 44. Circular Dependencies

Circular dependencies are forbidden.

Example:

```text
Feature A -> Feature B
Feature B -> Feature A
```

indicates poor responsibility separation.

Resolve by identifying:

* shared entity
* shared lower-level abstraction
* wrong ownership
* missing application composition layer

Do not hide circular dependencies with tooling hacks.

---

# Forbidden Patterns

## 45. Generic Base Components

Do not create speculative abstractions such as:

```text
BasePage
BaseFeature
BaseForm
BaseApiService
GenericCrudComponent<T>
UniversalTable
UniversalFormEngine
```

without demonstrated repeated semantics.

Reuse must preserve meaning, not merely reduce lines.

---

## 46. God Components

Avoid components that own:

```text
routing
fetching
business rules
form validation
global state
formatting
modal state
authorization logic
rendering
```

all at once.

Split by responsibility.

---

## 47. Business Logic in UI Primitives

Forbidden:

```text
atoms/Button
    ↓
knows booking policy
```

Forbidden:

```text
shared/Input
    ↓
calls profile API
```

Forbidden:

```text
Avatar
    ↓
loads user authorization state
```

UI primitives must remain reusable.

---

## 48. Raw API Calls in Pages

A Page should not become an API service.

Bad:

```text
TutorSearchPage
├── axios.get(...)
├── query construction
├── response mapping
├── error parsing
└── rendering
```

Better:

```text
TutorSearchPage
    ↓
TutorSearchFeature
    ↓
useTutorSearch
    ↓
searchTutors API
```

---

## 49. Global `utils/` Dumping Ground

Do not create:

```text
utils/
```

as a default location for unrelated functions.

Prefer responsibility-specific locations.

Examples:

```text
shared/lib/date/
shared/lib/format/
shared/api/
feature-specific helper
entity mapper
```

A generic utility folder tends to accumulate unrelated code.

---

## 50. Generic `services/` Folder

Do not create a Web folder named:

```text
services/
```

containing every API and every business function.

This name becomes ambiguous in a microservice system.

Prefer explicit ownership:

```text
features/<feature>/api/
entities/<entity>/api/
shared/api/
```

---

# Search Before Create

## 51. Required Workflow

Before creating:

* a component
* a hook
* a formatter
* an API client
* a state abstraction
* an entity type
* a feature helper

search existing Web code.

Decision order:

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

Do not create duplicate implementations because finding existing code takes
longer.

---

# Backend Boundary

## 52. Backend Is Read-Only During Web Tasks

During a Web-only task, these paths are read-only:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
```

If Web requires unsupported backend behavior:

```text
BACKEND_CONTRACT_GAP
```

See:

```text
docs/frontend/frontend-backend-boundary.md
```

The Web implementation must not silently modify backend code.

---

# Architecture Verification

## 53. Before Coding

Before creating files for a feature, determine:

```text
Feature owner
Page owner
Required entities
Required API contract
State owner
Reusable UI candidates
Backend contract sufficiency
```

Do not begin by creating folders.

Begin by identifying responsibilities.

---

## 54. During Coding

Continuously verify:

```text
Does this import respect dependency direction?

Is this component in the correct layer?

Is API access crossing a forbidden boundary?

Is state owned at the smallest valid scope?

Am I duplicating existing UI or API behavior?

Am I forcing feature logic into shared code?
```

---

## 55. After Coding

Inspect the changed-file set.

Verify:

* no backend file changed
* no infrastructure file changed
* no Gateway implementation changed
* no unrelated feature changed
* no dependency inversion was introduced
* no duplicate HTTP client was created
* no raw API calls exist inside UI primitives
* no higher-level module is imported from a lower-level layer

Automated architecture checks should be introduced where practical.

---

# Example End-to-End Flow

## 56. Tutor Search Example

A user opens:

```text
/tutors?subject=math
```

Architecture:

```text
Router
 ↓
TutorSearchPage
 ↓
TutorSearchFeature
 ↓
searchTutors()
 ↓
shared HTTP client
 ↓
API Gateway / published contract
```

Response:

```text
API response
 ↓
DTO mapping if required
 ↓
Tutor entity model
 ↓
TutorSearchFeature
 ↓
TutorCard
 ↓
Atomic UI primitives
```

This preserves:

```text
routing responsibility
feature responsibility
entity responsibility
transport boundary
UI composition
```

---

## 57. Booking Example

User clicks:

```text
Book Session
```

Flow:

```text
Button
 ↓ callback
Booking Feature
 ↓
Use feature mutation/API abstraction
 ↓
shared HTTP client
 ↓
Backend contract
```

The Button does not know:

```text
endpoint URL
authentication header
booking business rule
idempotency semantics
database behavior
```

The feature coordinates the user action.

---

# Architecture Change Rule

## 58. Do Not Change Architecture Incidentally

A feature implementation must not silently redefine:

```text
layer boundaries
Atomic Design meaning
API ownership
state architecture
dependency direction
```

If the current architecture genuinely cannot support a requirement cleanly:

```text
identify architecture problem
 ↓
document options
 ↓
make explicit architecture decision
 ↓
update documentation
 ↓
implement
```

Do not let implementation define architecture accidentally.

---

# Final Rule

## 59. Architectural Summary

TutorNET Web uses:

```text
APPLICATION STRUCTURE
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

combined with:

```text
ATOMIC DESIGN FOR REUSABLE UI
atoms
 ↓
molecules
 ↓
organisms
 ↓
templates
```

The two models serve different purposes.

The mandatory principles are:

```text
responsibility before folder name
dependency flows downward
UI does not own transport infrastructure
features own user capabilities
shared is not a dumping ground
Atomic Design is for UI composition
frontend consumes contracts
frontend does not silently change backend
search before create
reuse before create
```

The architecture is successful when a developer or AI agent can identify the
correct location and dependency direction before writing the code.
