---
id: tutor-net-rest-api
version: 1
applies_to:
  project: tutor-net-backend
roles:
  - architect
  - coder_fast
  - coder_strong
  - test_engineer
  - qa_verifier
---

# Tutor Net REST API Skill

Apply these rules to REST endpoints.

- base prefix `/api/v1`;
- use HTTP semantics instead of a universal response envelope;
- error responses use RFC 9457 Problem Details;
- validation is centralized;
- controllers translate HTTP only;
- no repository access from controllers;
- no infrastructure exceptions in responses;
- creation should use 201 + Location when a resource was created;
- use 204 where a successful command intentionally returns no body;
- use ETag/If-Match for resources where lost updates matter;
- missing required precondition -> 428;
- stale precondition -> 412;
- use cursor pagination for future feed/timeline use cases where appropriate.

Before adding an endpoint, search existing controllers, exception mappings,
request/response conventions, and tests. Reuse established behavior.
