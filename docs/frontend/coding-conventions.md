# TutorNET Frontend Coding Conventions

## 1. Purpose

This document defines coding conventions shared by:

- `frontend/web/**`
- `frontend/app/**`

The purpose is not to impose cosmetic uniformity.

The purpose is to preserve:

- predictable structure
- explicit responsibility
- readable code
- low coupling
- safe reuse
- clear ownership
- consistent naming
- stable architectural boundaries

These conventions complement:

- `docs/frontend/web-architecture.md`
- `docs/frontend/app-architecture.md`
- `docs/frontend/frontend-backend-boundary.md`

Architecture rules take precedence over style convenience.

---

## 2. General Principles

Frontend code should optimize for:

```text
clarity
explicit intent
small responsibility
predictable dependency direction
testability
safe change
maintainability
````

Do not optimize primarily for:

```text
shortest code
fewest files
maximum abstraction
clever syntax
generic reuse without evidence
```

Readable explicit code is preferred over hidden behavior.

---

## 3. One Responsibility per File

A file should have one clear primary responsibility.

Good:

```text
LoginViewModel.kt
LoginUseCase.kt
LoginUiState.kt
ProfileRepository.kt
ProfileRepositoryImpl.kt
TutorCard.tsx
SearchTutors.ts
```

Bad:

```text
LoginEverything.kt
Common.ts
Helpers.ts
Services.ts
Utils.ts
Manager.ts
```

A file may contain closely related private helpers.

It should not become a container for unrelated responsibilities.

---

## 4. Naming Must Express Responsibility

Names should describe what the code does or owns.

Prefer:

```text
LoginViewModel
SearchTutorsUseCase
ProfileRepository
ProfileRemoteDataSource
TutorCard
SearchInput
ApiErrorMapper
SessionFormatter
```

Avoid vague names:

```text
Manager
Handler
Helper
Processor
Common
Util
Service
Data
Stuff
General
```

unless the meaning is genuinely precise in context.

---

## 5. Search Before Create

Before creating any new:

* component
* ViewModel
* repository
* use case
* API client
* hook
* mapper
* formatter
* utility
* error abstraction
* state wrapper
* base class

search the existing codebase first.

Required decision order:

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

Creation is the last option.

---

## 6. Reuse Must Preserve Semantics

Do not reuse code merely because it looks similar.

Reuse is valid when:

* responsibility matches
* semantics match
* lifecycle matches
* state ownership matches
* dependency direction remains valid
* error behavior matches
* security expectations match

Do not force unrelated features through one generic abstraction.

---

## 7. No Premature Generic Abstractions

Do not create abstractions such as:

```text
BaseViewModel
BaseRepository<T>
GenericApiService<T>
GenericCrudHook<T>
GenericForm<T>
UniversalTable
UniversalModal
BasePage
BaseFeature
CommonManager
```

unless there is proven repeated behavior with the same semantics.

Three similar files are not automatically one abstraction.

Prefer duplication over the wrong abstraction when semantics differ.

---

## 8. No Dumping-Ground Files

The following patterns are forbidden as catch-all locations:

```text
Utils
Common
Helpers
Services
Managers
Misc
SharedStuff
General
```

Use responsibility-specific names.

Instead of:

```text
Utils.formatDate()
Utils.formatCurrency()
Utils.validateEmail()
```

prefer:

```text
DateFormatter
CurrencyFormatter
EmailValidator
```

or appropriately scoped functions in a focused module.

---

## 9. Naming by Layer

### Web

Common naming examples:

```text
ComponentName.tsx
useFeatureName.ts
featureNameApi.ts
featureNameMapper.ts
FeatureNamePage.tsx
FeatureNameForm.tsx
```

Avoid names that hide ownership.

Example:

```text
services.ts
api.ts
helpers.ts
```

at the application root are usually too broad.

---

### Mobile

Common naming examples:

```text
LoginScreen.kt
LoginViewModel.kt
LoginUiState.kt
LoginUiEvent.kt
LoginUseCase.kt
AuthRepository.kt
AuthRepositoryImpl.kt
AuthRemoteDataSource.kt
AuthApi.kt
LoginResponseDto.kt
```

Names should make layer responsibility visible.

---

## 10. Web Component Naming

React/UI components should use clear nouns or responsibility names.

Examples:

```text
Button
TutorCard
TutorRating
ProfileHeader
BookingForm
SearchFilterPanel
```

Avoid:

```text
Thing
ItemComponent
ReusableComponent
GenericBox
MainComponent
```

unless the name is truly meaningful.

---

## 11. Hooks Naming

Hooks should follow:

```text
useXxx
```

Examples:

```text
useTutorSearch
useCreateBooking
useAuthenticatedUser
useDebouncedValue
```

A hook should expose one coherent behavior.

Avoid large hooks that combine unrelated concerns.

---

## 12. Mobile ViewModel Naming

A ViewModel should be named after the presentation responsibility it owns.

Examples:

```text
LoginViewModel
ProfileViewModel
TutorSearchViewModel
BookingViewModel
```

Avoid generic names:

```text
MainViewModel
CommonViewModel
SharedViewModel
```

unless the scope is actually application-wide and explicitly justified.

---

## 13. Use Case Naming

Use Cases should express actions or queries.

Prefer verb-oriented names:

```text
LoginUseCase
SearchTutorsUseCase
BookSessionUseCase
UpdateProfileUseCase
LoadConversationUseCase
```

Avoid:

```text
UserService
ProfileManager
BookingProcessor
```

when the code is actually an application use case.

---

## 14. Repository Naming

Repository contracts should describe domain capability.

Examples:

```text
ProfileRepository
TutorRepository
BookingRepository
MessageRepository
```

Implementation:

```text
ProfileRepositoryImpl
TutorRepositoryImpl
```

Do not encode transport technology into the domain contract.

Bad:

```text
RetrofitProfileRepository
HttpProfileRepository
RoomProfileRepository
```

as domain interfaces.

Transport-specific names belong to implementation classes.

---

## 15. Data Source Naming

Infrastructure boundaries should be explicit.

Examples:

```text
ProfileRemoteDataSource
ProfileLocalDataSource
ProfileRemoteDataSourceImpl
ProfileLocalDataSourceImpl
```

Technology-specific implementation names are acceptable where useful:

```text
RetrofitProfileRemoteDataSource
RoomProfileLocalDataSource
```

---

## 16. DTO Naming

External transport models should make their role visible.

Examples:

```text
LoginRequestDto
LoginResponseDto
ProfileResponseDto
CreateBookingRequestDto
```

Do not name transport DTOs as if they are domain models.

Bad:

```text
User
Profile
Booking
```

if they actually represent raw HTTP payloads.

---

## 17. Domain Model Naming

Domain/client models should use business names.

Examples:

```text
User
Tutor
Profile
Booking
Session
Conversation
```

These models should not contain transport annotations unless explicitly required
by architecture.

---

## 18. UI Model Naming

When a presentation-specific model is needed, use an explicit suffix.

Examples:

```text
TutorUiModel
ProfileHeaderUiModel
SessionListItemUiModel
```

Do not create UI models mechanically if the domain model already fits the UI
without leaking presentation concerns.

---

## 19. Mapper Naming

Mapping functions/classes should clearly identify direction.

Examples:

```text
toDomain()
toDto()
toUiModel()
ProfileMapper
TutorDtoMapper
```

Avoid generic:

```text
Mapper
Converter
Transformer
```

with unclear ownership.

---

## 20. Boolean Naming

Boolean names should read naturally.

Prefer:

```text
isLoading
isAuthenticated
hasPermission
canBook
shouldRefresh
```

Avoid:

```text
loadingFlag
authStatusBool
bookAllowedValue
```

---

## 21. Event Naming

Events should express user or application intent.

Examples:

```text
Submit
Retry
EmailChanged
PasswordChanged
TutorSelected
BookingConfirmed
```

Avoid event names tied to UI implementation mechanics unless necessary.

---

## 22. Error Naming

Errors should describe meaning.

Examples:

```text
NetworkUnavailable
Unauthorized
ValidationFailed
BookingRejected
ProfileNotFound
```

Avoid:

```text
Error1
GenericError
ApiError2
UnknownThing
```

If structured backend error information exists, preserve it rather than
flattening it prematurely.

---

## 23. Constants

Use named constants when a value has domain or technical meaning.

Avoid unexplained magic values:

```text
5000
3
60
"ACTIVE"
```

Prefer:

```text
REQUEST_TIMEOUT_MS
MAX_RETRY_COUNT
SESSION_REFRESH_INTERVAL
```

Do not create a giant global constants file.

Keep constants close to their responsibility.

---

## 24. Configuration

Environment-dependent values must come from configuration.

Do not hard-code:

```text
API base URL
WebSocket URL
environment name
feature toggles
production endpoints
```

inside UI code.

Frontend configuration must never contain server secrets.

---

## 25. Import Discipline

Imports should respect architecture boundaries.

Examples of forbidden dependency direction:

```text
shared -> features
entity -> page
domain -> data implementation
domain -> UI framework
```

Do not use import aliases or deep paths to hide invalid dependency direction.

Architecture correctness matters more than import convenience.

---

## 26. Deep Imports

Avoid deep imports into another module's internal implementation.

Bad:

```text
features/booking/internal/state/private/BookingMachine
```

from unrelated modules.

Prefer an intentional public entry point where appropriate.

Example:

```text
features/booking
```

exports only supported APIs.

---

## 27. Circular Dependencies

Circular dependencies are forbidden.

If:

```text
A -> B
B -> A
```

investigate responsibility ownership.

Do not solve circular dependencies by:

* lazy imports
* global registries
* runtime lookups
* dependency injection hacks

The architecture should be corrected.

---

## 28. Comments

Comments should explain:

* why
* architectural constraint
* non-obvious trade-off
* external contract behavior
* edge-case reasoning

Comments should not restate obvious code.

Bad:

```text
// increment count
count++
```

Useful:

```text
// Keep client-side filtering disabled here because pagination is server-owned;
// filtering locally would produce incomplete results across pages.
```

---

## 29. TODO Comments

TODOs must be actionable.

Good:

```text
TODO: replace mock ProfileRepository after Profile API contract is approved.
```

Bad:

```text
TODO: fix later
```

Do not use TODO as a substitute for reporting architectural gaps.

Use:

```text
BACKEND_CONTRACT_GAP
```

where appropriate.

---

## 30. Dead Code

Do not keep:

* commented-out code
* obsolete implementations
* unused abstractions
* abandoned mocks
* duplicate clients

Version control already preserves history.

Delete dead code once replacement is verified.

---

## 31. Function Size

Functions should have one understandable responsibility.

Do not enforce arbitrary line-count limits.

Split a function when it combines multiple concerns such as:

```text
validation
network request
mapping
state mutation
logging
navigation
```

into one block.

---

## 32. Side Effects

Side effects should be explicit.

Examples:

```text
network call
local persistence
navigation
analytics
notification
logging
```

Do not hide side effects inside getters, formatters, or mapping functions.

A function named:

```text
formatDate()
```

must not trigger network access.

---

## 33. Pure Functions

Prefer pure functions for:

* mapping
* formatting
* validation
* derivation

when practical.

Pure functions are easier to test and reason about.

---

## 34. Null Handling

Do not use null as a generic application-state mechanism.

Avoid:

```text
null = loading
null = not loaded
null = error
null = empty
```

Use explicit state where semantics differ.

---

## 35. Error Handling

Do not catch broad exceptions merely to suppress them.

Bad:

```text
try {
   ...
} catch (Exception) {
}
```

or Web equivalent:

```text
catch {
}
```

Errors should either:

* be handled meaningfully
* be mapped
* be propagated
* be logged at the correct boundary

Do not silently swallow failures.

---

## 36. Logging

Never log:

* access tokens
* refresh tokens
* passwords
* authorization headers
* private credentials
* sensitive personal information

Do not log entire backend responses by default.

Logging should support diagnosis without leaking sensitive data.

---

## 37. Security-Sensitive Data

Secrets must not appear in:

```text
source files
frontend environment committed to repository
logs
test snapshots
mock payloads
screenshots
debug constants
```

Public frontend configuration is not the same as a server secret.

---

## 38. Web State Conventions

Classify state before choosing where it belongs.

Categories include:

```text
local UI state
feature state
server state
session/authentication state
URL state
persistent client state
```

Do not put everything into one global store.

---

## 39. Mobile State Conventions

ViewModel should expose immutable state.

Preferred:

```text
StateFlow<UiState>
```

or the project's selected equivalent.

UI must not directly mutate internal ViewModel state containers.

---

## 40. Raw HTTP Calls

Raw HTTP calls must not appear in:

### Web

```text
atoms
molecules
organisms
pages
random hooks
```

unless the file is the designated API/data abstraction.

### App

Raw HTTP must not appear in:

```text
Screen
Composable
ViewModel
UseCase
Domain model
```

Transport belongs to data/network infrastructure.

---

## 41. Backend Contract Discipline

Do not invent:

* fields
* endpoints
* error formats
* pagination
* enum values
* WebSocket events
* retry semantics
* authorization behavior

If the frontend requirement cannot be fulfilled by the current contract:

```text
BACKEND_CONTRACT_GAP
```

Do not silently modify backend source.

---

## 42. Mock Data

Mock data should be:

* clearly marked
* isolated
* replaceable
* contract-aligned

Do not scatter fake values directly into production UI components.

Bad:

```text
const tutor = {
  name: "Fake Tutor"
}
```

inside production component code.

Prefer a mock repository/data source or fixture.

---

## 43. Test Fixtures

Test fixtures should be located with test support code.

Do not mix test-only data into production implementation.

Fixtures should express relevant behavior, not recreate the entire production
database model.

---

## 44. Formatting

Use project-configured formatters.

Do not manually fight automated formatting.

For Web, rely on configured tools such as:

```text
Prettier
ESLint
```

if selected by the project.

For App, rely on configured tools such as:

```text
ktlint
Spotless
Detekt
```

if selected.

Do not introduce a second formatter with conflicting rules without an
architecture/tooling decision.

---

## 45. Linting

Lint violations should be fixed, not globally disabled.

Avoid:

```text
eslint-disable
@Suppress
@SuppressWarnings
```

unless:

* the warning is understood
* suppression is narrow
* a comment explains why where necessary

Do not disable rules project-wide to make a single file pass.

---

## 46. Type Safety

Prefer explicit types where they improve correctness.

Avoid bypassing type systems with:

```text
any
Object
Map<String, Any>
dynamic
unchecked casts
```

unless justified at an external boundary.

For Web, avoid unnecessary `any`.

For Kotlin, avoid unsafe casts where a typed representation is possible.

---

## 47. API Models Must Be Typed

Do not handle backend responses as arbitrary dictionaries/objects throughout
the application.

Define transport types at the API boundary.

This makes contract changes visible.

---

## 48. No Stringly-Typed Business Logic

Avoid:

```text
if (status == "abc")
```

throughout the UI when a stable typed representation exists.

Prefer typed enums/sealed types/value representations where appropriate.

Do not invent values not defined by contract.

---

## 49. Date and Time

Date/time parsing should be centralized enough to preserve consistent
semantics.

Do not manually parse timestamps differently in each component.

Do not guess timezone semantics.

If the backend contract does not define them and correctness depends on them:

```text
BACKEND_CONTRACT_GAP
```

---

## 50. Currency and Numeric Formatting

Use locale-aware formatting where required.

Do not scatter:

```text
value + " VND"
```

or equivalent manual formatting across components.

Use a focused formatter.

---

## 51. Accessibility

Web components should preserve semantic HTML and accessibility behavior.

Examples:

* buttons should be buttons
* form fields should have labels
* interactive elements should support keyboard navigation
* images should have meaningful alt behavior
* ARIA should be used deliberately, not as a replacement for semantic HTML

Accessibility behavior belongs to component quality, not later cleanup.

---

## 52. Mobile Accessibility

Mobile UI should use platform accessibility semantics appropriately.

Examples:

* content descriptions
* touch target size
* screen reader semantics
* meaningful focus behavior

Do not add decorative descriptions that create noisy accessibility output.

---

## 53. UI Text

User-facing text should not be scattered as arbitrary literals if the project
uses localization.

Once localization infrastructure exists, all user-facing text should follow it.

Do not create a second localization mechanism.

---

## 54. Reusable UI Components

A reusable component should have a stable, focused API.

Bad:

```text
TutorCard(
  doEverything = true,
  bookingMode = true,
  profileMode = true,
  searchMode = true,
  compactMode = true,
  adminMode = true
)
```

This often indicates unrelated responsibilities.

Prefer composition or separate feature wrappers.

---

## 55. Component Props / Parameters

Props and parameters should express intent.

Avoid passing giant objects merely because they are available.

Prefer:

```text
TutorCard(
    tutor = tutor,
    onSelected = ...
)
```

over passing global application state.

---

## 56. Avoid Prop Drilling by Architecture, Not Global State by Default

If data passes through many layers, first ask whether:

* ownership is wrong
* component composition is wrong
* context is appropriate
* feature boundary should expose an abstraction

Do not immediately move everything into global state.

---

## 57. Dependency Injection

For App, prefer constructor injection.

Avoid global service locators.

For Web, dependency injection may be lighter-weight through module composition,
providers, or explicit dependency passing.

Do not create a DI framework purely to mirror backend architecture.

---

## 58. Framework Abstractions

Do not wrap every framework API automatically.

For example, do not create:

```text
MyUseState
MyNavigation
MyHttp
MyButton
MyFlow
```

without a concrete reason.

Abstraction is justified when it protects:

* architecture boundary
* external dependency volatility
* testability
* repeated semantics

Not simply because "wrappers are cleaner".

---

## 59. Keep Technical Code Out of Business Feature Models

Do not add fields like:

```text
isLoading
httpStatus
rawJson
retrofitResponse
databaseEntity
```

to business/domain models merely for infrastructure convenience.

Use appropriate layer-specific models.

---

## 60. Feature Flags

Feature flag behavior should be centralized enough to remain consistent.

Do not scatter:

```text
if (env == "dev")
```

through UI code.

Use the project configuration/feature-flag abstraction if one exists.

---

## 61. No Backend Source Changes from Frontend Tasks

During frontend-only tasks, the following remain read-only:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
```

Do not modify them to make frontend code pass.

Report:

```text
BACKEND_CONTRACT_GAP
```

when required.

---

## 62. Change Scope

A task should modify the smallest coherent set of files.

Do not perform unrelated cleanup across the frontend while implementing a small
feature unless explicitly requested.

Avoid "while I'm here" refactoring.

---

## 63. Architecture Changes Need Explicit Decisions

Do not silently introduce:

```text
new global state library
new HTTP client
new DI framework
new navigation architecture
new persistence technology
new form framework
new design system architecture
new repository model
```

inside a feature task.

These are architecture/tooling decisions.

---

## 64. Dependency Addition Rule

Before adding a dependency:

1. search whether existing tooling already solves the problem
2. identify the concrete requirement
3. evaluate bundle/runtime impact
4. check maintenance/security implications
5. document why the dependency is needed

Do not add libraries for trivial functionality.

---

## 65. Generated Code

Generated code must be clearly identified.

Do not manually edit generated files unless the generator explicitly supports it.

Fix the source schema/configuration and regenerate instead.

---

## 66. Review Checklist

Before completing a frontend change, verify:

```text
[ ] correct feature/layer owns every file
[ ] dependency direction is valid
[ ] existing code was searched before new abstractions were created
[ ] no duplicate API client exists
[ ] no Utils/Common dumping ground was introduced
[ ] no generic base abstraction was introduced without evidence
[ ] no backend source was modified
[ ] no contract behavior was invented
[ ] no secrets were added
[ ] errors are not silently swallowed
[ ] state ownership is explicit
[ ] raw HTTP is kept at the correct boundary
[ ] naming communicates responsibility
[ ] tests cover meaningful behavior
```

---

## 67. Final Convention

The primary rule is:

> Code should make responsibility obvious.

A developer or AI agent should be able to look at:

```text
file name
folder
imports
public API
```

and understand:

```text
what this code owns
what it depends on
who may depend on it
whether it belongs to Web/App
whether it is UI/domain/data/infrastructure
```

If code placement or naming hides those answers, the design should be improved.
