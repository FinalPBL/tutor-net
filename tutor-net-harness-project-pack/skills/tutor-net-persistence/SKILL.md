---
id: tutor-net-persistence
version: 1
applies_to:
  project: tutor-net-backend
roles:
  - architect
  - coder_strong
  - test_engineer
  - qa_verifier
  - debugger
---

# Tutor Net Persistence Skill

Before adding or changing persistence:

1. Prove the table/column is required by an accepted use case.
2. Identify the owning bounded context.
3. Search existing schema, mappings, repositories, and migrations.
4. Determine required PK/FK/UNIQUE/CHECK constraints.
5. Determine concurrency/version requirements.
6. Determine query patterns before adding non-obvious indexes.

Rules:

- PostgreSQL is the business source of truth;
- Flyway owns schema migration;
- no production `ddl-auto=update/create/create-drop`;
- released migration files are immutable;
- application validation does not replace database constraints;
- do not add speculative social/AI/recommendation tables;
- Redis use requires an explicit consistency/failure policy;
- external network calls should not casually occur inside DB transactions;
- persistence entities must not leak into domain or REST contracts.
