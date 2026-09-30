# Frontend / Backend Boundary

## 1. Purpose

This document defines the mandatory ownership boundary between TutorNET
frontend code and backend code.

Its purpose is to prevent frontend implementation tasks from silently changing
backend behavior, contracts, persistence, or business logic merely to make a UI
implementation easier.

This boundary applies to both:

- `frontend/web/**`
- `frontend/app/**`

and to all AI coding agents working in those directories.

---

## 2. Core Rule

The core rule is:

> A frontend task does not grant permission to modify backend implementation.

During frontend-only work, backend code is read-only unless the task explicitly
authorizes backend changes.

This rule is architectural, not stylistic.

It exists to preserve:

- service ownership
- contract discipline
- review boundaries
- deployment independence
- change traceability
- separation between UI needs and backend business decisions

---

## 3. Frontend-Owned Paths

During a frontend task, the following paths are normally writable:

```text
frontend/**
docs/frontend/**
````

Depending on the exact task, frontend tooling/configuration that belongs to the
frontend workspace may also be writable.

Examples:

```text
frontend/web/package.json
frontend/web/src/**
frontend/app/app/**
frontend/app/build.gradle*
frontend/app/gradle/**
```

provided the task is actually related to those files.

---

## 4. Backend-Owned Paths

During a frontend-only task, the following areas are read-only:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
backend-owned database migrations
backend-owned runtime configuration
backend service tests
```

Frontend work MUST NOT silently modify these areas.

---

## 5. Explicitly Forbidden Frontend Behavior

A frontend task MUST NOT:

* modify backend controllers
* modify backend request DTOs
* modify backend response DTOs
* modify backend domain entities
* modify backend aggregates
* modify backend repositories
* modify backend application services/use cases
* modify backend database migrations
* add or remove backend tables
* change backend validation rules
* change authorization behavior
* change gateway routes
* enable backend capabilities
* add backend dependencies
* modify backend service configuration
* change backend event payloads
* invent backend fields
* invent backend endpoints
* bypass published contracts

unless the task explicitly includes and authorizes that backend change.

---

## 6. Read Is Allowed, Write Is Not

Frontend code may inspect backend source or documentation in order to understand:

* published endpoint behavior
* request/response structure
* error contracts
* authentication expectations
* authorization expectations
* pagination
* filtering
* idempotency requirements
* versioning
* enum values
* documented constraints

This does NOT create permission to modify those backend sources.

Conceptually:

```text
Frontend task
    ↓
may inspect backend
    ↓
may understand contract
    ↓
may implement client
```

but not:

```text
Frontend task
    ↓
inspects backend
    ↓
does not like current API
    ↓
edits backend
    ✗ FORBIDDEN
```

---

## 7. Published Contract Is the Boundary

Frontend should integrate through an explicit communication contract.

Preferred sources of truth include:

```text
contracts/openapi/**
contracts/events/**
authoritative backend API documentation
service-owned API contract documentation
```

The frontend must not derive undocumented assumptions from incidental backend
implementation details.

For example:

A JPA entity field is not automatically a public API field.

A backend internal enum is not automatically safe to expose.

A database column is not automatically available to frontend clients.

The contract is the boundary.

---

## 8. Backend DTO Is Not a Negotiation Shortcut

If the UI needs a field that is not present in the published response,
frontend code must not directly add that field to a backend DTO.

Example:

Frontend needs:

```text
avatarUrl
```

Current API:

```json
{
  "id": "123",
  "displayName": "Alice"
}
```

Forbidden response:

```text
AI opens profile-service response DTO
    ↓
adds avatarUrl
    ↓
updates controller
    ↓
frontend works
```

This is not frontend implementation.

This is a backend contract change.

It requires explicit backend ownership and review.

---

## 9. Backend Contract Gap Protocol

When frontend requirements cannot be implemented using the currently published
backend contract, report:

```text
BACKEND_CONTRACT_GAP
```

Do not silently modify backend code.

The report must contain:

```text
Consumer:
<web/app feature>

Frontend requirement:
<what the UI must be able to do>

Current contract:
<existing endpoint / response / behavior>

Gap:
<what is missing>

Why frontend-only implementation is insufficient:
<technical reason>

Proposed backend decision:
<minimal contract change that would solve the gap>

Frontend workaround:
<if any safe workaround exists>

Status:
BLOCKED / PARTIALLY_IMPLEMENTABLE
```

Example:

```text
BACKEND_CONTRACT_GAP

Consumer:
Web Tutor Profile page

Frontend requirement:
Display tutor avatar.

Current contract:
GET /api/v1/profiles/{id}

Current response:
id, displayName, bio

Gap:
No avatar/media reference is exposed.

Why frontend-only implementation is insufficient:
There is no authoritative field or endpoint from which the avatar can be derived.

Proposed backend decision:
Expose avatarUrl/avatarMediaId in the profile response or provide a separate
media lookup contract.

Frontend workaround:
None without inventing undocumented behavior.

Status:
BLOCKED
```

---

## 10. Stop at the Boundary

After reporting a `BACKEND_CONTRACT_GAP`, the frontend task must stop the
backend-related portion of the work.

It may continue with frontend parts that do not depend on the missing contract.

For example:

```text
Profile screen
├── layout              → continue
├── loading state       → continue
├── error state         → continue
├── avatar binding      → blocked by contract gap
└── profile text fields → continue
```

The AI must not cross the ownership boundary to finish the blocked portion.

---

## 11. Contracts May Be Changed Only Explicitly

A frontend task may change a contract only when the task explicitly says that
a contract change is allowed.

Even then:

```text
contracts/**
```

must not be treated as frontend-owned business logic.

A contract change should represent an agreed cross-boundary decision.

If a contract change implies backend implementation work, that backend work is
still separately owned.

Conceptually:

```text
Frontend need identified
        ↓
contract decision approved
        ↓
contract updated
        ↓
backend implementation
        ↓
frontend integration
```

not:

```text
frontend changes contract
        ↓
assumes backend already supports it
```

---

## 12. Do Not Invent API Behavior

Frontend MUST NOT invent:

* response fields
* request fields
* enum values
* status codes
* pagination format
* date format
* sorting semantics
* error codes
* authentication rules
* authorization rules
* idempotency semantics
* retry guarantees
* websocket events
* Kafka events
* cache behavior

because they are convenient for the UI.

If behavior is undocumented or uncertain, treat it as unknown.

---

## 13. No Direct Database Assumptions

Frontend must never derive behavior from database assumptions.

Forbidden reasoning:

```text
The database probably has user.avatar_url
therefore frontend can expect avatarUrl
```

or:

```text
There is probably a profile_status column
therefore frontend can send ACTIVE / INACTIVE
```

Frontend operates against contracts, not database schema.

---

## 14. No Backend Validation Duplication as Authority

Frontend may implement client-side validation for UX.

Example:

```text
email format
required field
minimum length
date selection constraints
```

But frontend validation is not authoritative.

Backend validation remains the final authority.

Therefore:

```text
frontend validation
    = user experience

backend validation
    = authoritative business/API enforcement
```

Do not weaken backend rules because frontend already validates.

Do not assume frontend validation makes backend validation unnecessary.

---

## 15. Authentication Boundary

Frontend may:

* obtain tokens through approved authentication flows
* attach tokens according to contract
* react to 401/403
* maintain client-side session state
* hide/show UI based on known permissions for UX

Frontend may NOT:

* become the authoritative authorization layer
* mint trusted backend credentials
* embed server secrets
* bypass backend authorization
* assume hidden buttons equal access control

Example:

```text
Hide Delete button
```

is UX.

It is not authorization.

Backend must still reject unauthorized deletion.

---

## 16. Gateway Boundary

Frontend consumes Gateway behavior but does not own Gateway behavior.

During frontend tasks, frontend MUST NOT:

* add routes to API Gateway
* change route predicates
* change rate limits
* alter token relay behavior
* change CORS policy
* change gateway authentication
* rewrite backend path mappings

without explicit Gateway scope authorization.

If frontend requires a new Gateway route, report it as a boundary gap.

---

## 17. Service Ownership Boundary

Frontend must not decide which backend service should own a business rule.

Example:

```text
Web needs "CanUserBookTutor"
```

Frontend must not arbitrarily add logic to:

```text
profile-service
```

or:

```text
marketplace-service
```

or:

```text
scheduling-service
```

That is an architecture/service-boundary decision.

Report the capability requirement instead.

---

## 18. No Cross-Service Client Composition by Guesswork

Frontend must not compose internal service APIs merely because multiple
services exist.

Preferred topology is:

```text
Frontend
    ↓
API Gateway / published API surface
    ↓
backend services
```

If the architecture exposes certain services directly, that must be an explicit
decision.

Frontend should not discover internal service URLs and call them arbitrarily.

---

## 19. Error Contract Boundary

Frontend should consume structured backend errors.

If backend uses a documented error structure such as Problem Details,
frontend should map that structure deliberately.

Do not parse incidental message strings such as:

```text
"User not found"
```

to derive business decisions if a structured code/type is available.

If frontend requires a stable error distinction but backend does not provide one:

```text
BACKEND_CONTRACT_GAP
```

may be appropriate.

---

## 20. Date and Time Boundary

Frontend must not invent timezone semantics.

If backend returns timestamps, frontend must know whether they are:

* UTC
* offset-aware
* local service time
* date-only
* time-only

If semantics are not defined, do not guess.

Report the ambiguity as a contract issue where it materially affects behavior.

---

## 21. Pagination Boundary

Frontend must not invent pagination rules.

Examples of contract-owned concerns:

* page numbering starts at 0 or 1
* cursor vs offset
* page size limits
* total count availability
* stable sorting
* continuation token semantics

Frontend must consume the defined contract.

---

## 22. Retry Boundary

Frontend must not blindly retry mutating operations.

For example:

```text
POST booking
```

must not automatically retry just because a network timeout occurred.

Retry safety depends on backend semantics such as:

* idempotency
* request identity
* operation guarantees

If retry behavior is not defined, do not invent it.

---

## 23. Idempotency Boundary

If an endpoint documents an idempotency mechanism, frontend may use it.

Example:

```text
Idempotency-Key
```

But frontend must not assume every POST is idempotent.

Do not generate or attach idempotency keys to arbitrary endpoints without
documented support.

---

## 24. WebSocket Boundary

Frontend may consume documented WebSocket channels/messages.

It must not invent:

* event names
* payload shapes
* reconnect semantics
* acknowledgment behavior
* ordering guarantees

If the required event does not exist:

```text
BACKEND_CONTRACT_GAP
```

---

## 25. Mobile Offline Behavior

The Mobile app may cache or persist data locally for offline UX.

This does not grant permission to redefine backend ownership.

Local storage is a client concern.

Server truth remains controlled by backend contracts.

Any conflict-resolution or synchronization semantics must be explicitly designed.

Do not invent merge rules.

---

## 26. Mocking Does Not Define Production Contract

Frontend may use mocks during development.

However:

```text
mock response
```

does not become the production API contract.

Mocks must be derived from documented contracts or clearly labeled as provisional.

Do not let temporary mock fields silently become assumptions in production code.

---

## 27. Contract-First UI Development

When backend is not yet implemented, frontend may proceed contract-first if an
approved contract exists.

Example:

```text
OpenAPI contract
    ↓
typed client / mock
    ↓
frontend feature
```

This is valid.

What is invalid:

```text
UI design
    ↓
frontend invents response JSON
    ↓
backend later forced to match it
```

unless that JSON has been formally accepted as the API contract.

---

## 28. Temporary Mock Rules

Temporary mock implementations must be clearly separated from production data
access.

Preferred conceptual structure:

```text
Feature
   ↓
Repository / API abstraction
   ├── Production implementation
   └── Mock implementation
```

Do not scatter hard-coded fake data throughout UI components.

Mocks must be easy to remove.

---

## 29. Backend Change Request Format

When a frontend team intentionally requests a backend change, document it
explicitly.

Recommended structure:

```text
BACKEND_CHANGE_REQUEST

Consumer:
<feature/client>

Current API:
<endpoint/contract>

Requested change:
<minimal change>

Reason:
<why current contract is insufficient>

Compatibility impact:
<breaking/non-breaking>

Suggested acceptance criteria:
<observable behavior>

Frontend dependency:
<what remains blocked>
```

This separates:

```text
frontend implementation
```

from:

```text
backend architecture/change decision
```

---

## 30. AI Coding Rule

Before modifying any file during a frontend task, an AI coding agent must classify
the target path.

Classification:

```text
FRONTEND_OWNED
FRONTEND_DOCS
CONTRACT_SHARED
BACKEND_READ_ONLY
INFRASTRUCTURE_READ_ONLY
UNKNOWN
```

If classification is:

```text
BACKEND_READ_ONLY
INFRASTRUCTURE_READ_ONLY
UNKNOWN
```

the AI must not modify the file unless explicit authorization is present.

---

## 31. Required Pre-Write Check

For frontend tasks, AI must perform the equivalent reasoning:

```text
1. What frontend application owns this feature?
2. What existing frontend code can be reused?
3. What API contract already exists?
4. Can the requirement be implemented using that contract?
5. Does the proposed change touch backend-owned paths?
```

If answer to #5 is yes without explicit backend scope:

STOP.

---

## 32. Required Post-Change Check

After frontend changes, verify:

```text
git diff
```

or equivalent change inventory.

Confirm:

* no backend service source changed
* no backend migration changed
* no Gateway implementation changed
* no template changed
* no infrastructure changed
* no contract changed unless explicitly authorized

A frontend task should be able to prove its write boundary.

---

## 33. Allowed Cross-Boundary Work

Cross-boundary work is allowed only when the task explicitly says so.

Examples:

```text
Implement Web profile page AND extend Profile API response
```

or:

```text
Update mobile client and backend authentication endpoint together
```

In that case the task is not frontend-only.

The work must be treated as a multi-boundary change.

Each side must still follow its own architecture rules.

---

## 34. Multi-Boundary Change Rule

Even when frontend and backend are changed together, do not collapse their
architectures.

Example:

```text
Frontend requirement
    ↓
contract update
    ↓
backend implementation
    ↓
frontend integration
```

Each part remains separately owned and testable.

Do not put frontend-specific concepts into backend domain models merely because
both are changed in the same task.

---

## 35. Forbidden "Make It Work" Behavior

The following behavior is explicitly forbidden:

```text
UI test fails
    ↓
AI changes backend response
```

```text
Frontend type does not match API
    ↓
AI changes backend DTO
```

```text
Mobile cannot deserialize response
    ↓
AI changes backend serialization
```

```text
Web wants simpler routing
    ↓
AI changes Gateway route
```

unless the task explicitly includes those backend changes.

The correct default is:

```text
investigate
    ↓
identify contract mismatch
    ↓
report boundary gap
```

---

## 36. Why This Boundary Exists

Without this rule, AI-assisted development can gradually create hidden coupling:

```text
frontend convenience
    ↓
backend implementation drift
    ↓
undocumented contract changes
    ↓
other clients break
    ↓
services become coupled to one UI
```

TutorNET must instead preserve:

```text
Backend owns business capability
Frontend owns presentation/client behavior
Contract connects them
```

That separation allows:

* Web and App to evolve independently
* backend services to remain client-agnostic
* API changes to be reviewable
* deployment units to remain independent
* AI coding agents to operate within predictable scope

---

## 37. Final Rule

When uncertain:

> Do not modify backend code from a frontend task.

Inspect the contract.

Implement what is supported.

Report what is missing.

Escalate the contract gap explicitly.

Do not silently cross the boundary.
