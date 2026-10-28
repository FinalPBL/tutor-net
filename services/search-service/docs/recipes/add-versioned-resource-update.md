# Recipe: Add a Versioned Resource Update

`VersionEtag` is a reusable HTTP utility, not a generic persistence or controller implementation.
The service owns its aggregate version and response mapping.

1. Return `VersionEtag.fromVersion(version)` as the resource response `ETag`.
2. For an update where lost updates matter, obtain the request `If-Match` value and call
   `VersionEtag.requireMatch(ifMatch, currentVersion)` before mutation.
3. The existing `GlobalExceptionHandler` maps missing required `If-Match` to RFC 9457 `428` and
   stale preconditions to `412`.
4. Keep `Idempotency-Key` separate: it protects retry duplicate execution; ETag/If-Match protects
   concurrent state changes.
5. Add behavior tests for ETag representation, valid precondition, stale precondition, and any
   service-specific version transition.

Use `If-None-Match` only where the resource contract requires it; do not invent a global policy.
