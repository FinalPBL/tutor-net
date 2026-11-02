# TutorNET Frontend Testing Strategy

## 1. Purpose

This document defines the testing strategy for TutorNET frontend applications:

- `frontend/web/**`
- `frontend/app/**`

The purpose is to ensure that tests protect:

- user-visible behavior
- state transitions
- architectural boundaries
- API contract integration
- feature behavior
- mapping correctness
- error handling
- navigation behavior
- reusable UI behavior

Tests must support confident change.

Tests must not exist merely to increase test count or coverage percentage.

---

## 2. Testing Principles

TutorNET frontend testing follows these principles:

```text
test behavior
not implementation details

test responsibility
at the correct architectural layer

prefer deterministic tests
over fragile environment-dependent tests

mock at boundaries
not everywhere

protect contracts
without coupling tests to backend implementation

architecture rules
should be automated where practical
````

The goal is not:

```text
100% coverage at any cost
```

The goal is:

```text
meaningful confidence
```

---

## 3. Test Pyramid

Frontend testing should broadly follow:

```text
            E2E
             ▲
             │
       Integration Tests
             ▲
             │
      Component / UI Tests
             ▲
             │
          Unit Tests
```

The lower layers should normally contain more tests.

Conceptually:

```text
many fast unit tests

fewer component/integration tests

small number of critical E2E tests
```

Do not invert the pyramid by testing every feature only through full browser or
device automation.

---

## 4. What Unit Tests Protect

Unit tests should protect isolated behavior.

Typical Web targets:

```text
formatters
mappers
validators
reducers
selectors
feature logic
state transitions
API normalization
pure hooks where appropriate
```

Typical Mobile targets:

```text
ViewModel
UseCase
Mapper
Repository behavior
validation
state transitions
domain/application rules
```

Unit tests should be:

* fast
* deterministic
* isolated
* readable

---

## 5. Do Not Test Trivial Code Mechanically

Not every function requires a dedicated test.

Avoid tests such as:

```text
given getName()
when called
then returns name
```

when the code contains no meaningful behavior.

Prioritize:

```text
branching behavior
state transitions
mapping
error handling
domain/application rules
edge cases
```

---

# Web Testing

## 6. Web Test Categories

Web testing may include:

```text
unit tests
component tests
feature tests
API boundary tests
routing tests
accessibility checks
integration tests
E2E tests
```

The exact toolchain depends on the selected Web stack.

Architecture rules are independent of the test framework.

---

## 7. Atomic Component Tests

Atomic Design components should be tested according to their responsibility.

### Atom

Test behavior such as:

```text
rendering
disabled state
loading state
callback invocation
accessibility behavior
```

Do not test framework internals.

Example:

```text
Button
```

should not need tests for:

```text
React rendering algorithm
browser event implementation
```

---

## 8. Molecule Tests

Molecules may be tested for:

```text
composition behavior
input/output interaction
validation presentation
callback propagation
```

Example:

```text
SearchInput
```

may test:

```text
typing changes value
submit triggers callback
disabled state prevents submission
```

It should not test backend API behavior directly.

---

## 9. Organism Tests

Organisms may test:

```text
combined UI behavior
data rendering
interaction composition
conditional presentation
```

Example:

```text
TutorCard
```

may test:

```text
tutor information rendered
rating displayed
select callback invoked
disabled action hidden
```

It should not require a real backend.

---

## 10. Page Tests

Page tests should focus on route-level composition and behavior.

Examples:

```text
correct feature rendered
route parameter passed correctly
loading state displayed
error state displayed
empty state displayed
```

Pages should not require testing raw API details if those details are already
protected at lower boundaries.

---

## 11. Feature Tests

Features deserve tests for user-facing behavior.

Example:

```text
Booking Feature
```

may test:

```text
form accepts valid input
invalid input is rejected
submission enters loading state
success state appears
business rejection is displayed correctly
retry behavior follows architecture
```

Use dependency boundaries so feature tests do not require a real backend.

---

## 12. Hook Tests

Hooks should be tested when they contain meaningful behavior.

Do not test a hook merely because it exists.

Useful targets include:

```text
state transitions
debounce behavior
retry behavior
derived state
feature orchestration
```

Do not duplicate tests already covered at another layer without reason.

---

## 13. Web API Boundary Tests

API boundary tests should protect:

```text
request mapping
response mapping
error normalization
header behavior
authentication integration
pagination mapping
contract assumptions
```

They should not test backend business implementation.

Example:

```text
given ProfileResponseDto
when mapped
then expected Profile model
```

This protects the frontend boundary.

---

## 14. HTTP Client Tests

Shared HTTP infrastructure may be tested for:

```text
base URL behavior
auth header attachment
correlation header behavior
timeout mapping
structured error parsing
```

Do not test third-party HTTP libraries themselves.

Test TutorNET configuration and behavior around them.

---

## 15. Web Routing Tests

Routing tests should protect:

```text
route-to-page mapping
required route parameters
protected-route behavior
not-found behavior
redirect behavior
```

Do not treat route guards as security tests.

Backend authorization remains authoritative.

---

## 16. Web Accessibility Tests

Critical reusable UI should support automated accessibility checks where
practical.

Examples:

```text
button semantics
form labels
keyboard navigation
dialog semantics
image alt behavior
```

Automated accessibility tests do not replace manual accessibility review.

---

# Mobile Testing

## 17. Mobile Test Categories

Mobile testing may include:

```text
unit tests
ViewModel tests
UseCase tests
Repository tests
Data Source tests
Compose UI tests
navigation tests
integration tests
device/instrumentation tests
E2E tests
```

Use the cheapest reliable test layer for each behavior.

---

## 18. ViewModel Tests

ViewModels are a high-value unit-test target.

Test:

```text
initial state
user events
loading transitions
success transitions
error transitions
retry behavior
effect generation
```

Example:

```text
Given LoginUseCase returns success

When Submit event is received

Then:
loading = true
followed by success state
```

ViewModel tests should not require Retrofit or Room.

Use test doubles for dependencies.

---

## 19. StateFlow Testing

When a ViewModel exposes:

```text
StateFlow<UiState>
```

tests should verify observable state transitions.

Do not inspect private mutable state directly.

Test the public contract.

Example:

```text
initial
 ↓
loading
 ↓
success
```

or:

```text
initial
 ↓
loading
 ↓
error
```

---

## 20. UI Event Tests

When explicit UI events exist, test meaningful event behavior.

Examples:

```text
EmailChanged
PasswordChanged
Submit
Retry
TutorSelected
```

Avoid testing event classes themselves when they are simple data holders.

Test what the ViewModel does with them.

---

## 21. UI Effect Tests

One-time effects may be tested for:

```text
navigation
snackbar
external intent
one-time confirmation
```

Ensure effects are not emitted repeatedly because of state recreation.

---

## 22. Use Case Tests

Use Cases should be tested when they contain meaningful behavior.

Examples:

```text
combine repository results
validate application rules
transform domain data
coordinate multiple dependencies
enforce operation sequence
```

If a Use Case is a trivial one-line pass-through, avoid writing ceremony-only
tests unless the project deliberately requires it.

---

## 23. Repository Tests

Repository implementation tests should protect:

```text
remote/local coordination
mapping
cache policy
fallback behavior
error conversion
persistence behavior
```

Example:

```text
Given remote returns ProfileResponseDto

When repository.getProfile()

Then:
DTO is mapped
domain Profile is returned
```

Another example:

```text
Given remote fails
and cached data exists

When repository policy permits fallback

Then cached Profile is returned
```

Only test fallback if such policy actually exists.

Do not invent cache behavior in tests.

---

## 24. Data Source Tests

Remote Data Source tests may protect:

```text
API invocation
request construction
response parsing
transport mapping
```

Local Data Source tests may protect:

```text
Room persistence
DataStore behavior
cache serialization
local read/write semantics
```

Test only responsibilities owned by that Data Source.

---

## 25. Mapper Tests

Mappers are high-value test targets when they protect layer boundaries.

Example:

```text
ProfileResponseDto
 ↓
Profile
```

Test:

```text
field mapping
null handling
date conversion
enum conversion
nested model conversion
```

Do not test trivial identity mapping excessively.

---

## 26. Compose UI Tests

Compose UI tests should focus on user-visible behavior.

Examples:

```text
state rendered correctly
button enabled/disabled
text displayed
user action forwarded
loading indicator shown
error state displayed
```

Do not reach through the UI to test repository internals.

---

## 27. Navigation Tests

Navigation tests may verify:

```text
screen destination
route arguments
back behavior
auth flow navigation
deep-link behavior
```

Keep navigation behavior separate from backend business behavior.

---

# Contract Testing

## 28. Frontend Contract Tests

Frontend contract tests protect assumptions made about external APIs.

They may validate:

```text
request shape
response shape
required fields
optional fields
enum values
error format
pagination structure
```

They do not grant permission to redefine the backend contract.

---

## 29. Contract Source

Contract tests must derive from an authoritative source.

Preferred:

```text
contracts/openapi/**
authoritative backend API documentation
generated schema
approved event contract
```

Do not derive production contract tests from temporary mock JSON alone.

---

## 30. Contract Drift

If frontend tests fail because the backend contract changed:

Do not automatically modify frontend assumptions or backend implementation.

First determine:

```text
was the contract intentionally changed?
is the frontend outdated?
is the backend violating the contract?
```

Then update the correct owner.

---

## 31. Backend Contract Gap During Testing

If a frontend test exposes a missing backend capability:

Report:

```text
BACKEND_CONTRACT_GAP
```

Do not modify:

```text
services/**
gateway/**
spring-backend-microservice-template/**
```

merely to make the frontend test pass.

---

# Integration Testing

## 32. Integration Test Scope

Frontend integration tests should verify multiple frontend boundaries working
together.

Examples:

```text
feature + API abstraction
repository + data source + mapper
ViewModel + UseCase + fake repository
page + feature + routing
```

Integration tests should remain deterministic where possible.

---

## 33. Avoid Real External Dependencies by Default

Most frontend integration tests should not require:

```text
production backend
real database
real authentication provider
real third-party services
```

Use controlled test boundaries.

Real-system integration belongs in dedicated environments or E2E tests.

---

## 34. Mock Server

A mock HTTP server may be used for API integration tests.

It should simulate:

```text
documented contract behavior
```

not arbitrary frontend wishes.

The mock server must not become the source of truth.

The real contract remains authoritative.

---

# End-to-End Testing

## 35. E2E Purpose

E2E tests protect critical user journeys.

Examples:

```text
login
search tutor
view tutor profile
book session
send message
review completed session
```

E2E tests should be limited to flows where full-system confidence provides
significant value.

---

## 36. Do Not Test Everything Through E2E

E2E tests are:

```text
slower
more expensive
more environment-dependent
more fragile
```

Do not use E2E as the primary testing mechanism for every UI state.

Use lower layers whenever possible.

---

## 37. E2E Ownership

A failing E2E test must not automatically trigger random cross-layer changes.

Investigate:

```text
frontend defect?
contract mismatch?
backend defect?
environment problem?
test defect?
```

Do not change multiple systems until ownership is known.

---

# Test Doubles

## 38. Types of Test Doubles

Use test doubles deliberately.

Possible forms:

```text
fake
stub
mock
spy
```

Choose based on test purpose.

Do not mock every dependency automatically.

---

## 39. Prefer Fakes for Stateful Boundaries

A small in-memory fake may be clearer than extensive interaction mocking.

Example:

```text
FakeProfileRepository
```

may be suitable for ViewModel tests.

It can provide deterministic states without tying tests to implementation
details.

---

## 40. Mock External Boundaries

Mocking is most valuable at external boundaries such as:

```text
HTTP client
repository
data source
local persistence
analytics
navigation side effect
```

Avoid mocking simple pure functions.

---

## 41. Avoid Over-Mocking

A test that mocks every object may only prove that mocks were configured.

Bad pattern:

```text
mock ViewModel dependency
mock mapper
mock formatter
mock model
mock state
mock callback
mock everything
```

Prefer real pure collaborators when they are fast and deterministic.

---

## 42. Verify Outcomes Before Interactions

Prefer:

```text
Then UiState == expected
```

over:

```text
verify method X called exactly once
```

when observable behavior is what matters.

Interaction verification is useful when the interaction itself is the contract.

---

# Test Data

## 43. Test Fixtures

Use focused fixtures.

Example:

```text
validTutor()
activeSession()
unauthorizedProblem()
```

Avoid giant fixture objects containing dozens of irrelevant fields.

Tests should make relevant data obvious.

---

## 44. Test Builders

Builders may be used when test models are complex and repeated.

Do not introduce generic fixture frameworks prematurely.

Prefer readable, local fixtures first.

---

## 45. Production Data

Never use:

```text
real user tokens
real passwords
production credentials
real private customer data
```

in tests.

Use synthetic data.

---

# Error Testing

## 46. Error Paths Must Be Tested

Do not test only successful behavior.

Important features should consider:

```text
network unavailable
timeout
401
403
404
validation error
business rejection
unexpected server error
empty response
malformed response where relevant
```

Test only states relevant to that feature.

---

## 47. Loading State Tests

Remote operations should have deterministic loading behavior.

Example:

```text
before request
 ↓
loading
 ↓
success/error
```

Tests should protect against:

```text
loading stuck forever
duplicate submissions
incorrect previous-state retention
```

when relevant.

---

## 48. Empty State Tests

Lists/search results should distinguish where relevant:

```text
not loaded
loading
empty
error
data available
```

Do not let `[]` accidentally mean every possible state.

---

# Architecture Tests

## 49. Architecture Rules Should Be Automated

Where practical, automate architecture boundaries.

Examples for Web:

```text
shared must not import features
entities must not import pages
Atomic UI primitives must not import feature API
```

Examples for App:

```text
domain must not depend on Retrofit
domain must not depend on Room
domain must not depend on Compose
presentation must not depend on data implementation
```

Tool choice depends on the technology stack.

The rule matters more than the specific tool.

---

## 50. Import Boundary Tests

Web may use lint/import-boundary tooling to enforce:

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

This should complement, not replace, human architecture review.

---

## 51. Mobile Dependency Tests

If Mobile is split into Gradle modules, Gradle dependency structure can enforce
boundaries.

If it remains one module, static analysis/tests may still detect forbidden
imports.

Do not rely only on documentation once automated enforcement is feasible.

---

# Regression Testing

## 52. Bug Fix Rule

When fixing a meaningful defect:

```text
reproduce bug
 ↓
add test that fails for the defect
 ↓
fix implementation
 ↓
test passes
```

where practical.

This converts the bug into a regression guard.

---

## 53. Do Not Add Snapshot Tests Blindly

Snapshot testing may be useful in limited scenarios.

Do not snapshot huge component trees merely because the framework allows it.

Large snapshots often:

```text
change frequently
hide meaningful differences
encourage automatic acceptance
```

Prefer behavior assertions.

---

# CI Expectations

## 54. Frontend Verification in CI

Each frontend application should eventually have independent CI.

Conceptually:

```text
frontend/web/** changed
        ↓
Web CI
        ↓
install
lint
type-check
test
build
```

and:

```text
frontend/app/** changed
        ↓
App CI
        ↓
compile
static analysis
unit tests
build
```

Web and App should not require backend source compilation merely to validate
frontend code.

---

## 55. Path-Aware CI

Monorepo CI should be path-aware.

Example:

```text
change only:
frontend/web/**
```

should not require:

```text
build all backend services
build mobile app
deploy backend
```

without a demonstrated dependency.

Similarly:

```text
frontend/app/**
```

should trigger App-relevant validation.

---

## 56. Contract Changes

When:

```text
contracts/**
```

changes, CI may need to validate affected clients and services.

This is different from ordinary frontend-only changes.

Contract changes should be treated as cross-boundary changes.

---

# Coverage

## 57. Coverage Is a Signal, Not the Goal

Coverage metrics may identify untested code.

They must not become the architecture goal.

High coverage can coexist with poor tests.

Example:

```text
100% line coverage
```

does not prove:

```text
correct contract handling
correct state transitions
correct architecture
correct UX
```

Use coverage as evidence, not as proof of quality.

---

## 58. Coverage Priorities

Prioritize meaningful coverage for:

```text
ViewModels
Use Cases with logic
mappers
repository behavior
feature state
critical reusable UI
error handling
contract mapping
```

Do not write meaningless assertions to satisfy a percentage.

---

# Flaky Tests

## 59. Flaky Tests Are Defects

A test that randomly passes or fails reduces trust in CI.

Do not normalize:

```text
rerun until green
```

as the solution.

Investigate:

```text
timing
shared mutable state
real network dependency
random ordering
uncontrolled coroutine scheduling
browser timing
test-data leakage
```

Fix the underlying nondeterminism.

---

## 60. Time Control

Code that depends on time should use controllable abstractions where needed.

Avoid tests that rely on:

```text
Thread.sleep
arbitrary delay
real wall clock
```

if deterministic alternatives exist.

---

## 61. Async Testing

Async tests should wait on explicit state/condition changes rather than arbitrary
time delays.

Examples:

```text
await state == Success
```

instead of:

```text
sleep 2000ms
```

where the test framework supports it.

---

# Backend Boundary Enforcement

## 62. Frontend Test Failure Does Not Authorize Backend Changes

This rule is mandatory.

A failing Web/App test does not grant permission to modify:

```text
services/**
gateway/**
spring-backend-microservice-template/**
templates/**
infrastructure/**
```

Example:

```text
Web test expects avatarUrl
backend does not expose avatarUrl
```

Incorrect:

```text
edit backend DTO until Web test passes
```

Correct:

```text
verify contract
 ↓
identify missing capability
 ↓
BACKEND_CONTRACT_GAP
```

---

## 63. Contract Mismatch Classification

When a frontend test detects a mismatch, classify it as one of:

```text
FRONTEND_DEFECT
FRONTEND_OUTDATED_CONTRACT
BACKEND_CONTRACT_VIOLATION
CONTRACT_GAP
TEST_DEFECT
ENVIRONMENT_FAILURE
```

Do not modify code before classification.

---

# Test Placement

## 64. Tests Should Follow Ownership

Tests should be located near or clearly mapped to the code they protect.

Web examples:

```text
features/booking/
├── api/
├── model/
├── ui/
└── __tests__/
```

or project-standard colocated test files.

Mobile examples:

```text
src/test/java/.../feature/auth/
src/androidTest/java/.../feature/auth/
```

Exact structure depends on framework/tooling.

Ownership must remain obvious.

---

## 65. Do Not Create a Global Test Dumping Ground

Avoid:

```text
tests/
├── test1
├── test2
├── random
├── misc
```

with no relation to feature ownership.

Shared testing utilities may exist, but test behavior should remain close to the
responsibility it protects.

---

# Test Naming

## 66. Test Names Should Describe Behavior

Good:

```text
returns empty state when search has no results

emits authentication error when login returns 401

maps ProfileResponseDto to Profile

disables booking submission while request is in progress
```

Avoid:

```text
test1
testLogin
works
successTest
repositoryTest
```

Test names should communicate scenario and expectation.

---

## 67. Given / When / Then

Tests should generally make scenario structure clear.

Conceptually:

```text
Given
    initial conditions

When
    action occurs

Then
    observable outcome
```

This does not require literal comments in every test.

The structure should be understandable.

---

# Forbidden Testing Patterns

## 68. Testing Private Methods

Avoid direct testing of private implementation details.

Test behavior through the public boundary.

If a private function is too complex to test indirectly, it may represent a
missing responsibility that should be extracted.

---

## 69. Testing Framework Internals

Do not test:

```text
React
Compose
Retrofit
Room
HTTP library
state library
```

themselves.

Test how TutorNET configures and uses them.

---

## 70. Over-Specified Interaction Tests

Avoid tests tied to exact internal call order unless order is meaningful.

Example:

```text
verify mapper called once
verify repository called once
verify helper called twice
```

may become fragile without protecting user behavior.

Prefer final state/result assertions.

---

## 71. Empty Assertions

Forbidden:

```text
assertTrue(true)
```

or tests that only check:

```text
object != null
```

without meaningful behavior.

---

## 72. Ignoring Tests to Make CI Green

Do not:

```text
skip
disable
ignore
```

a failing test merely to complete a feature.

If a test is invalid, fix or remove it with justification.

If code is wrong, fix code.

If environment blocks execution, report:

```text
NOT_RUN_ENVIRONMENT_LIMITATION
```

instead of pretending PASS.

---

# Verification Before Completion

## 73. Required Test Review

Before completing a frontend feature, ask:

```text
What behavior changed?

What existing tests protect it?

What new failure modes were introduced?

Does the feature need a new test?

Does the backend contract remain unchanged?

Did any architecture boundary change?
```

---

## 74. Changed-File Verification

After frontend work, inspect the changed-file set.

Confirm:

```text
no backend code changed
no backend migration changed
no Gateway implementation changed
no infrastructure changed
no unrelated feature changed
no test-only shortcut entered production code
```

---

## 75. Test Result Reporting

When reporting verification, distinguish:

```text
PASS
FAIL
NOT_RUN
NOT_RUN_ENVIRONMENT_LIMITATION
```

Do not label a test suite PASS if it did not run.

Report:

```text
command
exit code
test count
failures
errors
skips
relevant environment limitations
```

where available.

---

# Recommended Verification Model

## 76. Web

A future Web verification pipeline should conceptually include:

```text
dependency install
        ↓
format/lint
        ↓
type check
        ↓
unit/component tests
        ↓
architecture checks
        ↓
production build
```

E2E may run separately because of its higher cost.

---

## 77. Mobile

A future App verification pipeline should conceptually include:

```text
Gradle dependency resolution
        ↓
format/static analysis
        ↓
unit tests
        ↓
architecture checks
        ↓
build
        ↓
instrumented tests where environment supports them
```

Do not claim device/instrumented tests PASS if no emulator/device is available.

---

# Final Testing Principles

## 78. Summary

TutorNET frontend testing follows these rules:

```text
test behavior, not private implementation

test each responsibility at the correct layer

ViewModel tests protect UI state orchestration

UseCase tests protect meaningful application logic

Repository tests protect data coordination

Mapper tests protect boundaries

UI tests protect visible behavior

Contract tests protect frontend assumptions

E2E protects a small set of critical journeys

architecture rules should be automated where practical

frontend tests do not authorize backend modification

environment-blocked tests are NOT_RUN, not PASS

search before creating new test infrastructure
```

The testing strategy is successful when failures make ownership clear.

A failed test should help answer:

```text
what behavior broke?

which layer owns it?

which contract is involved?

is this frontend, backend, contract, environment, or test failure?
```

without requiring random changes across the repository.
