---
id: tutor-net-architecture
version: 2
applies_to:
  project: tutor-net-backend
roles:
  - requirements_analyst
  - architect
  - coder_fast
  - coder_strong
  - qa_verifier
  - debugger
  - integrator
---

# Tutor Net Architecture Skill

Use this skill when locating, designing, implementing, reviewing, or repairing code in Tutor Net Backend.

Before creating a file or abstraction:

1. Identify the owning bounded context.
2. Use Serena semantic search for existing symbols and equivalent behavior when available.
3. Inspect references/callers of the target behavior.
4. Identify related tests.
5. Verify the intended dependency direction.

Rules:

- top level is bounded-context-first;
- inside a bounded context use `domain/application/infrastructure/presentation`;
- domain must not depend on Spring, Jakarta, Redis, HTTP, application, infrastructure, presentation, or platform;
- executable application entry points belong in `application.usecase`;
- controllers/security delivery adapters call use cases, not repositories, outbound ports, or internal application services;
- technology contracts owned by application belong in `application.port.out`;
- DDD repository contracts belong in `domain.repository` only for real domain concepts;
- infrastructure implements repository/port contracts and must not leak persistence entities outward;
- do not recreate a broad `AuthenticationService` that groups unrelated use cases;
- do not create generic BaseService/BaseController/BaseRepository frameworks;
- do not create empty future modules;
- do not create unused value objects/services only to make the package tree appear DDD-like;
- do not create `common`, `shared`, or `utils` dumping grounds;
- cross-context code must not import another context's infrastructure internals.

When reviewing a change, explicitly check:

- duplicate abstraction risk;
- wrong module placement;
- accidental layer inversion;
- presentation bypassing use cases;
- missed references;
- speculative architecture.
