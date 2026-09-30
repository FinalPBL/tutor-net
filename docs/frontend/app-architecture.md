# TutorNET Mobile App Architecture

## 1. Purpose

This document defines the architecture of the TutorNET Mobile application.

The Mobile application uses:

```text
feature-first package organization
+
MVVM for presentation
+
Use Case / Domain boundary
+
Repository Pattern
+
Remote / Local Data Source abstraction
````

These concepts serve different responsibilities.

MVVM is not the entire application architecture.

MVVM primarily defines how presentation state and user interaction are managed.

Networking, persistence, domain rules, mapping, repositories, and feature
boundaries are defined separately.

---

## 2. Architectural Goals

The Mobile architecture must provide:

* predictable feature ownership
* clear dependency direction
* testable ViewModels
* independent domain logic
* isolated networking and persistence
* explicit state flow
* safe API contract integration
* reusable technical infrastructure
* low coupling between features
* clear separation between presentation and data access

The architecture exists to answer:

```text
Where does this code belong?

Which feature owns this behavior?

Can this layer depend on Android?

Can this class call Retrofit?

Who owns this state?

Who maps API DTOs?

Where should business rules live?
```

---

## 3. Canonical Structure

The intended conceptual structure is:

```text
frontend/app/
│
├── AGENTS.md
├── README.md
│
└── app/
    └── src/
        └── main/
            └── java/
                └── com/
                    └── tutornet/
                        └── app/
                            │
                            ├── core/
                            │   ├── network/
                            │   ├── database/
                            │   ├── navigation/
                            │   ├── design/
                            │   ├── error/
                            │   ├── config/
                            │   └── util/
                            │
                            └── feature/
                                │
                                ├── auth/
                                │   ├── presentation/
                                │   ├── domain/
                                │   └── data/
                                │
                                ├── profile/
                                │   ├── presentation/
                                │   ├── domain/
                                │   └── data/
                                │
                                ├── tutorsearch/
                                │   ├── presentation/
                                │   ├── domain/
                                │   └── data/
                                │
                                └── ...
```

The exact package names may evolve.

The responsibility boundaries must not.

---

## 4. Why Feature-First

TutorNET uses feature-first organization.

Preferred:

```text
feature/
├── auth/
├── profile/
├── booking/
├── messaging/
└── search/
```

instead of:

```text
viewmodels/
repositories/
screens/
usecases/
models/
```

at the application root.

Feature-first keeps related code close together.

Example:

```text
feature/profile/
├── presentation/
├── domain/
└── data/
```

contains the code required to implement the Profile feature.

This reduces cross-feature coupling and makes ownership easier to understand.

---

## 5. Runtime Flow

The normal interaction flow is:

```text
UI
 ↓ user event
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

Data and state flow back toward the UI:

```text
Remote / Local Data Source
 ↓
Repository
 ↓
Use Case
 ↓
ViewModel
 ↓
UiState
 ↓
UI
```

The UI must not bypass this flow without a deliberate architecture reason.

---

# Presentation Layer

## 6. Presentation Responsibility

The `presentation/` layer owns:

* Compose screens
* UI components
* ViewModels
* UI state
* UI events
* presentation mapping where needed
* navigation interaction
* user interaction orchestration

Example:

```text
feature/auth/presentation/
├── LoginScreen.kt
├── LoginViewModel.kt
├── LoginUiState.kt
├── LoginUiEvent.kt
└── components/
```

---

## 7. View Responsibility

A View / Compose Screen is responsible for:

* rendering UI state
* collecting observable state
* forwarding user events
* triggering navigation callbacks
* presentation-only interaction

A View must not:

* call Retrofit directly
* call Room DAO directly
* contain repository implementation
* contain persistence logic
* own business rules
* perform raw HTTP requests
* construct SQL queries
* become a service locator

Bad:

```text
LoginScreen
 ↓
Retrofit.login()
```

Required:

```text
LoginScreen
 ↓
LoginViewModel
 ↓
LoginUseCase
```

---

## 8. Stateless UI Preference

Where practical, UI components should receive:

```text
state
callbacks
```

rather than directly accessing infrastructure.

Example:

```kotlin
LoginContent(
    state = state,
    onEmailChanged = viewModel::onEmailChanged,
    onPasswordChanged = viewModel::onPasswordChanged,
    onSubmit = viewModel::onSubmit
)
```

This improves:

* testability
* previewability
* reuse
* separation of concerns

---

## 9. ViewModel Responsibility

A ViewModel owns presentation-state orchestration.

Typical responsibilities:

* receive UI events
* call use cases
* expose immutable UI state
* convert domain/application results into UI state
* coordinate loading/error/success presentation state
* trigger one-time UI effects where necessary

A ViewModel is not a business-service layer.

---

## 10. ViewModel Must Not

A ViewModel must not:

* perform raw Retrofit calls
* call Room DAOs directly
* contain SQL
* own persistence details
* know HTTP serialization details
* parse raw backend JSON
* implement reusable business rules
* contain every transformation in the feature
* depend on concrete repository implementations

Bad:

```text
LoginViewModel
├── Retrofit
├── SharedPreferences
├── Room DAO
├── token parsing
├── business validation
└── UI state
```

This is a God ViewModel.

---

## 11. ViewModel Dependency Direction

Preferred:

```text
ViewModel
 ↓
UseCase
 ↓
Repository interface
```

Not:

```text
ViewModel
 ↓
RepositoryImpl
```

and not:

```text
ViewModel
 ↓
RetrofitService
```

The ViewModel should depend on abstractions appropriate to the feature boundary.

---

# UI State

## 12. Immutable UI State

Prefer immutable UI state.

Example:

```kotlin
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val errorMessage: String? = null
)
```

State should describe what the UI needs to render.

The UI should not mutate shared state objects directly.

---

## 13. StateFlow Direction

Preferred direction:

```text
ViewModel
 ↓
StateFlow<UiState>
 ↓
UI
```

User interaction travels in the opposite direction:

```text
UI
 ↓ event
ViewModel
```

This creates one predictable state flow.

---

## 14. UI Event

User intent may be represented explicitly when useful.

Examples:

```text
LoginUiEvent.EmailChanged
LoginUiEvent.PasswordChanged
LoginUiEvent.Submit
```

Do not create event classes mechanically for trivial components.

Use them when they make state transitions and behavior clearer.

---

## 15. UI Effect

One-time effects are different from persistent state.

Examples:

```text
NavigateToHome
ShowSnackbar
OpenExternalLink
```

Do not model one-time effects as permanent state if doing so causes repeated
execution after recomposition or recreation.

Use a deliberate effect mechanism appropriate to the chosen stack.

---

# Domain Layer

## 16. Domain Responsibility

The `domain/` layer contains feature-level business/application abstractions
that should remain independent from Android infrastructure.

Typical contents:

```text
domain/
├── model/
├── repository/
└── usecase/
```

The exact structure should follow actual complexity.

Do not create empty folders only to satisfy a pattern.

---

## 17. Domain Independence

The domain layer must not depend on:

* Compose
* Activity
* Fragment
* Android View classes
* Retrofit
* OkHttp implementation details
* Room
* SQLite
* HTTP DTOs
* JSON annotations
* Android persistence implementation

Conceptually:

```text
domain
    independent
```

---

## 18. Domain Model

Domain models represent concepts used by the feature.

Example:

```kotlin
data class Tutor(
    val id: TutorId,
    val displayName: String,
    val rating: Double
)
```

A domain model should not exist merely because the backend has a DTO.

Create domain models when they provide a meaningful boundary.

If the API representation is simple and stable, unnecessary mapping should not
be introduced mechanically.

---

## 19. Use Case

A Use Case represents an application action or query.

Examples:

```text
Login
GetTutorProfile
SearchTutors
BookSession
SendMessage
LoadConversation
UpdateProfile
```

A Use Case should express intent.

Example:

```kotlin
class LoginUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(
        email: String,
        password: String
    ): Result<UserSession> {
        return repository.login(email, password)
    }
}
```

Use Cases should not know Retrofit or Room implementation details.

---

## 20. Do Not Create Use Cases Mechanically

Do not create one-line Use Cases purely because the architecture diagram shows
a Use Case layer.

For example:

```text
ViewModel
 ↓
GetUserUseCase
 ↓
repository.getUser()
```

may be unnecessary if the Use Case adds no meaningful behavior and the feature
is trivial.

Use Cases are justified when they:

* express application intent
* coordinate domain behavior
* combine repositories
* enforce application rules
* provide reusable operations
* improve testability and separation

Architecture should not become ceremony.

---

## 21. Repository Contract

Repository interfaces belong to the domain side of the feature.

Example:

```kotlin
interface ProfileRepository {
    suspend fun getProfile(id: String): Result<Profile>
}
```

The interface describes what the feature needs.

It must not expose transport implementation details.

Avoid:

```kotlin
interface ProfileRepository {
    suspend fun getProfile(): Response<ProfileResponseDto>
}
```

because this leaks Retrofit/transport semantics into the domain boundary.

---

# Data Layer

## 22. Data Responsibility

The `data/` layer owns infrastructure implementation for the feature.

Typical contents:

```text
data/
├── remote/
├── local/
├── dto/
├── mapper/
└── repository/
```

Create only required subdirectories.

---

## 23. Repository Implementation

Repository implementation belongs to the data layer.

Example:

```text
ProfileRepository
       ↑
       |
ProfileRepositoryImpl
```

The implementation may coordinate:

* remote API
* local cache
* Room
* preferences
* mapping
* synchronization

The domain interface must remain independent.

---

## 24. Remote Data Source

A Remote Data Source owns remote transport interaction.

Example:

```kotlin
interface ProfileRemoteDataSource {
    suspend fun getProfile(id: String): ProfileResponseDto
}
```

Implementation:

```text
RetrofitProfileRemoteDataSource
```

may depend on:

```text
Retrofit
HTTP DTO
API service definition
network error mapping
```

It must not render UI.

---

## 25. Local Data Source

A Local Data Source owns client-side persistence.

Examples:

```text
Room
DataStore
SharedPreferences
encrypted local storage
cache files
```

Example:

```text
ProfileLocalDataSource
```

may expose persistence-oriented operations to a repository implementation.

It should not leak Room entities into presentation.

---

## 26. DTO Ownership

DTOs belong at the external transport boundary.

Example:

```text
data/remote/dto/ProfileResponseDto.kt
```

DTOs may contain:

* serialization annotations
* API field names
* nullable transport fields
* transport-specific nesting

These concerns must not spread throughout the application.

---

## 27. Mapper

Where meaningful:

```text
DTO
 ↓
Mapper
 ↓
Domain Model
```

Example:

```kotlin
fun ProfileResponseDto.toDomain(): Profile
```

A mapper may also convert:

```text
Domain Model
 ↓
Local Entity
```

or:

```text
Local Entity
 ↓
Domain Model
```

Mapping protects layer boundaries.

Do not add mapper classes merely to satisfy a pattern when representations are
truly identical and no boundary benefit exists.

---

# Dependency Direction

## 28. Canonical Dependency Rule

Within a feature:

```text
presentation
     ↓
   domain

data
  ↓
domain
```

Domain does not depend on presentation.

Domain does not depend on data.

Conceptually:

```text
presentation ───→ domain ←─── data
```

Infrastructure points toward domain contracts.

---

## 29. Allowed Dependencies

Default matrix:

```text
FROM           MAY DEPEND ON
------------------------------------------
presentation   domain, selected core UI
domain         domain-only/core abstractions
data           domain, technical core
core           generic technical dependencies only
```

The exact dependency graph may vary by module setup.

The direction must remain equivalent.

---

## 30. Forbidden Dependencies

Forbidden:

```text
domain -> presentation
domain -> Retrofit
domain -> Room
domain -> Compose
domain -> Android UI
domain -> data implementation
```

Forbidden:

```text
data -> presentation
```

unless a narrow framework requirement explicitly justifies it.

Forbidden:

```text
feature/auth/domain
    ↓
feature/profile/presentation
```

Features must not depend arbitrarily on each other's presentation internals.

---

# Core

## 31. `core/`

The `core/` package contains technical abstractions shared across multiple
features.

Examples:

```text
core/network/
core/database/
core/navigation/
core/design/
core/error/
core/config/
```

It must remain business-neutral where possible.

---

## 32. Core Is Not a Dumping Ground

Do not put feature behavior into:

```text
core/
```

just because multiple features use it.

Bad:

```text
core/TutorBookingManager.kt
core/ProfileBusinessRules.kt
core/MessageUseCase.kt
```

Those responsibilities belong to owning features.

---

## 33. `core/network/`

May contain:

* Retrofit configuration
* OkHttp configuration
* interceptors
* common headers
* authentication token attachment
* transport error normalization
* common serialization configuration

It must not own feature endpoints.

Bad:

```text
core/network/TutorBookingApi.kt
```

if booking owns that API contract.

---

## 34. `core/database/`

May contain:

* Room database setup
* database configuration
* shared converters
* generic persistence infrastructure

Feature-specific DAOs/entities should remain near their feature when practical,
unless the chosen database module architecture requires central registration.

Even then, ownership should remain documented.

---

# API Access

## 35. Raw Network Access

Screens and ViewModels must not perform raw HTTP calls.

Forbidden:

```text
Screen
 ↓
Retrofit
```

Forbidden:

```text
ViewModel
 ↓
OkHttp
```

Required:

```text
ViewModel
 ↓
UseCase
 ↓
Repository
 ↓
RemoteDataSource
 ↓
Retrofit
```

for non-trivial feature behavior.

---

## 36. API Contract Discipline

Mobile consumes the published backend contract.

It must not invent:

* endpoint paths
* response fields
* enum values
* error codes
* pagination behavior
* WebSocket payloads
* retry semantics
* idempotency guarantees

If required backend support is missing:

```text
BACKEND_CONTRACT_GAP
```

See:

```text
docs/frontend/frontend-backend-boundary.md
```

---

# Error Handling

## 37. Error Boundary

Low-level transport errors should not leak directly into UI.

Bad:

```text
IOException
HttpException
Retrofit Response
 ↓
Compose Screen
```

Preferred:

```text
network error
 ↓
data-layer normalization
 ↓
domain/application result
 ↓
ViewModel
 ↓
UiState
```

The application should preserve enough information for correct behavior.

---

## 38. Error Categories

The application should distinguish meaningful categories such as:

```text
network unavailable
timeout
authentication failure
authorization failure
validation failure
business rejection
not found
unexpected server failure
local persistence failure
```

Do not flatten everything into:

```text
Unknown error
```

too early.

---

# Authentication

## 39. Authentication Responsibility

The app may own:

* login presentation
* token storage
* authenticated session state
* logout UX
* token attachment
* session expiration behavior

The backend remains authoritative for:

* authentication validation
* authorization
* permission enforcement
* business access control

---

## 40. Token Storage

Tokens must not be scattered across features.

Authentication persistence should have one clear owner.

Use platform-appropriate secure storage.

Do not place tokens in:

* arbitrary singleton objects
* UI state
* source code
* logs

---

## 41. HTTP Authentication

Common token attachment belongs in network infrastructure.

Features should not manually add:

```text
Authorization: Bearer ...
```

to every API call independently.

Centralize this concern.

---

# Offline and Local Persistence

## 42. Local Data Is Not Server Authority

Local persistence exists for:

* caching
* offline UX
* performance
* temporary state
* user convenience

It does not redefine backend ownership.

Server-authoritative business data remains controlled by backend contracts.

---

## 43. Offline Synchronization

Do not invent synchronization/conflict-resolution rules.

If the app supports offline mutation, the architecture must explicitly define:

* queued operations
* retry policy
* idempotency
* conflict detection
* merge policy
* authoritative source
* failure handling

Until such architecture exists, do not silently implement offline writes.

---

# Navigation

## 44. Navigation Ownership

Global navigation infrastructure belongs in:

```text
core/navigation/
```

or the chosen application navigation module.

Feature presentation may expose navigation intents/callbacks.

ViewModels should not depend directly on concrete navigation controllers unless
the chosen framework architecture explicitly requires it.

Prefer separation between:

```text
state/business interaction
```

and:

```text
navigation execution
```

---

# Models

## 45. API DTO vs Domain Model vs UI Model

These models have different possible responsibilities.

```text
API DTO
    ↓
Domain Model
    ↓
UI Model
```

Not every feature needs all three.

Use separate models when they protect meaningful boundaries.

### API DTO

Represents transport format.

### Domain Model

Represents feature/domain meaning.

### UI Model

Represents presentation-ready data when needed.

Avoid model proliferation without purpose.

---

## 46. UI Model

A UI-specific model may be useful when presentation requires:

* formatted strings
* grouped sections
* display labels
* derived presentation state

Do not pollute domain models with Android presentation requirements just to avoid
mapping.

---

# Feature Boundaries

## 47. Feature Ownership

Each feature should own its behavior.

Examples:

```text
feature/auth
feature/profile
feature/booking
feature/messaging
```

Avoid arbitrary cross-feature imports.

If two features need the same business concept, evaluate whether that concept
belongs to:

* a lower-level shared domain module
* core technical infrastructure
* a dedicated common contract
* one owning feature with an exposed interface

Do not move everything into `core`.

---

## 48. Cross-Feature Dependency

Feature A should not depend on Feature B's internal ViewModel, Screen, or data
implementation.

Bad:

```text
booking
 ↓
profile.presentation.ProfileViewModel
```

If Booking needs profile information, depend on an appropriate domain/interface
boundary.

---

# DI

## 49. Dependency Injection

The selected DI framework may wire:

* ViewModels
* Use Cases
* repository interfaces
* repository implementations
* data sources
* network clients
* database dependencies

DI exists to assemble dependencies.

DI must not become a service locator.

Avoid:

```text
GlobalContainer.get<T>()
```

throughout application code.

Prefer constructor injection.

---

# Testing

## 50. Test Boundaries

Important units include:

```text
ViewModel
UseCase
Repository implementation
Mapper
Data source adapter
UI behavior
navigation behavior
```

Test responsibility at its natural layer.

Examples:

ViewModel test:

```text
given use case result
when event received
then expected UiState
```

Repository test:

```text
given remote/local behavior
when repository called
then mapping/cache behavior is correct
```

---

## 51. Avoid Implementation-Detail Tests

Do not test private methods simply because they exist.

Prefer observable behavior.

Tests should protect:

* state transitions
* business/application behavior
* mapping
* contract handling
* error handling

---

# Forbidden Patterns

## 52. God ViewModel

A ViewModel must not become:

```text
UI state
+
Retrofit
+
Room
+
navigation
+
business rules
+
cache
+
formatting
+
authorization
```

Split responsibilities.

---

## 53. BaseViewModel

Do not create:

```text
BaseViewModel
```

merely because many ViewModels exist.

Common behavior should be extracted only when semantics are genuinely shared.

Generic inheritance often hides behavior and increases coupling.

---

## 54. BaseRepository

Do not create:

```text
BaseRepository<T>
GenericRepository<T>
CrudRepository<T>
```

for application business features merely to reduce duplicated CRUD code.

Repository interfaces should express feature/domain needs.

---

## 55. Generic Result Abstraction

Do not create new universal wrappers such as:

```text
Resource<T>
ApiResult<T>
ResultState<T>
ResponseState<T>
```

without first checking whether the project already has an agreed result/error
model.

Duplicate wrappers create mapping complexity and inconsistent semantics.

SEARCH BEFORE CREATE.

---

## 56. Utils Dumping Ground

Avoid:

```text
core/util/Utils.kt
```

containing unrelated helpers.

Prefer narrow responsibility:

```text
DateFormatter
EmailValidator
LocaleProvider
Clock
```

and keep feature-specific helpers inside their feature.

---

## 57. Direct DAO Access From ViewModel

Forbidden:

```text
ViewModel
 ↓
Room DAO
```

This bypasses repository ownership.

---

## 58. Direct Retrofit Access From ViewModel

Forbidden:

```text
ViewModel
 ↓
Retrofit API
```

This couples presentation to transport.

---

## 59. Business Logic in Compose

Forbidden:

```text
Composable
 ↓
calculates booking eligibility
```

if booking eligibility is reusable application/domain behavior.

The UI renders the result.

It does not own the rule.

---

# Search Before Create

## 60. Required Workflow

Before creating:

* ViewModel
* Use Case
* Repository
* Data Source
* API service
* error model
* network interceptor
* local storage abstraction
* mapper
* UI component

search the existing app.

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

Do not duplicate infrastructure.

---

# Backend Boundary

## 61. Backend Is Read-Only During App Tasks

During an App-only task, these paths are read-only:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
```

The app may inspect published backend contracts.

It must not silently modify backend code.

If the required capability does not exist:

```text
BACKEND_CONTRACT_GAP
```

---

# Architecture Verification

## 62. Before Coding

Before implementing a feature, determine:

```text
feature owner
required screen
required ViewModel
required use cases
required repository contract
remote/local data requirements
backend API contract
state model
error model
navigation behavior
```

Do not begin by creating all folders from the architecture diagram.

Create only required responsibilities.

---

## 63. During Coding

Verify:

```text
Does presentation depend only on allowed layers?

Does domain remain Android-independent?

Does data implement domain contracts?

Does ViewModel avoid transport/persistence details?

Does UI only render state and forward intent?

Am I duplicating existing infrastructure?

Am I inventing backend behavior?
```

---

## 64. After Coding

Inspect all changed files.

Verify:

* no backend source changed
* no backend migration changed
* no Gateway implementation changed
* no unrelated feature changed
* no domain dependency on Retrofit/Room/Compose
* no ViewModel directly calls Retrofit
* no Screen directly calls repository/data source
* no duplicate network infrastructure was created
* no optional capability assumption was invented

---

# Example End-to-End Flow

## 65. Login Example

User enters credentials:

```text
LoginScreen
 ↓ event
LoginViewModel
 ↓
LoginUseCase
 ↓
AuthRepository
 ↓
AuthRepositoryImpl
 ↓
AuthRemoteDataSource
 ↓
Retrofit AuthApi
```

Response:

```text
LoginResponseDto
 ↓ mapper
UserSession
 ↓
LoginUseCase
 ↓
LoginViewModel
 ↓
LoginUiState
 ↓
LoginScreen
```

The Screen does not know:

* endpoint URL
* JSON structure
* token persistence implementation
* HTTP client configuration

---

## 66. Tutor Search Example

Flow:

```text
TutorSearchScreen
 ↓
TutorSearchViewModel
 ↓
SearchTutorsUseCase
 ↓
TutorRepository
 ↓
TutorRepositoryImpl
 ↓
TutorRemoteDataSource
 ↓
Backend API
```

Response:

```text
TutorResponseDto
 ↓
mapper
 ↓
Tutor
 ↓
ViewModel
 ↓
TutorSearchUiState
 ↓
UI
```

---

## 67. Cached Profile Example

Repository may coordinate both sources:

```text
ProfileRepositoryImpl
    ├── ProfileRemoteDataSource
    └── ProfileLocalDataSource
```

Policy may be:

```text
read local
 ↓
refresh remote
 ↓
update local
 ↓
return domain model
```

But this policy must be explicit.

Do not automatically implement cache strategies merely because local storage
exists.

---

# Architecture Change Rule

## 68. Do Not Change Architecture Incidentally

A feature implementation must not silently redefine:

* MVVM responsibility
* repository ownership
* feature boundaries
* dependency direction
* network infrastructure
* error model
* state architecture

If the architecture cannot support a requirement cleanly:

```text
identify problem
 ↓
evaluate options
 ↓
make architecture decision
 ↓
update documentation
 ↓
implement
```

Do not let implementation silently become the new architecture.

---

# Final Architecture Summary

## 69. Canonical Model

TutorNET Mobile uses:

```text
feature-first ownership
```

with:

```text
presentation
     ↓
   domain
     ↑
    data
```

Presentation uses MVVM:

```text
View
 ↓ events
ViewModel
 ↓
UseCase
```

Data access uses:

```text
Repository Contract
        ↑
Repository Implementation
        ↓
Remote / Local Data Source
```

State returns through:

```text
Data
 ↓
Domain
 ↓
ViewModel
 ↓
StateFlow
 ↓
UI
```

The mandatory principles are:

```text
feature owns behavior
View renders state
ViewModel orchestrates presentation
UseCase expresses application intent
Domain remains framework-independent
Repository contract belongs to domain
Repository implementation belongs to data
Data Sources own transport/persistence
DTOs do not leak through the application
backend is consumed through contracts
frontend does not silently modify backend
search before create
reuse before create
```

The architecture is successful when a developer or AI agent can identify the
correct feature, layer, and dependency direction before writing code.
