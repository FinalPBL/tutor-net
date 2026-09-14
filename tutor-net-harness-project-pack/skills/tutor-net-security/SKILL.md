---
id: tutor-net-security
version: 1
applies_to:
  project: tutor-net-backend
roles:
  - architect
  - coder_strong
  - test_engineer
  - qa_verifier
  - debugger
  - security
---

# Tutor Net Security Skill

For identity/authentication/authorization work, inspect the existing auth model
and security tests before changing code.

Required principles:

- User and Account are distinct concepts;
- one User may have multiple authentication providers;
- OAuth account linking must not rely on email equality alone;
- access JWTs are not persisted;
- JWT uses jti and session/auth-version semantics as designed;
- refresh tokens are opaque and persisted only as digest/hash;
- refresh tokens rotate;
- refresh-token reuse must be detectable;
- current-session logout revokes refresh state and may blacklist the access jti;
- logout-all invalidates old auth versions and active refresh sessions;
- authorization is permission-oriented RBAC;
- passwords use standard adaptive hashing;
- secrets/tokens/passwords never enter logs;
- login errors must not expose account existence;
- browser cookie auth requires deliberate CSRF/CORS/cookie policy.

Do not weaken security checks to make a test pass.
