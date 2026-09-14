---
id: tutor-net-testing
version: 1
applies_to:
  project: tutor-net-backend
roles:
  - test_engineer
  - qa_verifier
  - debugger
  - final_reviewer
---

# Tutor Net Testing Skill

Tests must validate behavior and architectural boundaries, not implementation
accidents.

Expected test categories when applicable:

- domain unit tests for invariants;
- application use-case tests;
- REST contract/integration tests;
- PostgreSQL/Flyway integration tests;
- security/authentication tests;
- optimistic-concurrency and ETag tests;
- architecture tests with ArchUnit;
- module-boundary verification with Spring Modulith.

Rules:

- do not weaken assertions to make gates pass;
- production code must not be modified by the Test Engineer;
- use Testcontainers for infrastructure behavior that depends on PostgreSQL or
  Redis semantics where justified;
- RFC 9457 structure must be contract-tested;
- stale ETag behavior must be tested where If-Match is required;
- authentication tests must include negative/replay/revocation cases when those
  features are implemented;
- deferred business domains must not receive speculative tests.
