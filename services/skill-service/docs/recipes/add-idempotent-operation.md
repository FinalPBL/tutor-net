# Recipe: Add an Idempotent HTTP Operation

Use this only when the operation's replay semantics are explicitly defined and safe.

1. Design the inbound port/use case and decide the stable server-owned operation name.
2. Add `@IdempotentOperation("service.action.v1")` to the MVC handler method (or its controller
   type if every operation on that type has the same semantics). Do not use the annotation for
   multipart, streaming, client-log, or undefined replay semantics.
3. Ensure caller identity comes from `CurrentActorProvider`; never from request JSON, IP, or an
   Authorization token value.
4. Define deterministic response behavior. The platform stores/replays status, body, and media
   type only.
5. If the operation relies on optimistic concurrency, use `VersionEtag.requireMatch` with the
   aggregate version; the incoming `If-Match` is part of the idempotency fingerprint.
6. Add tests for opt-in, same exact raw bytes replay, changed raw bytes conflict, different caller
   isolation, body preservation, and bounded-body rejection.
7. Update the operation API documentation.

The platform record namespace is operation + trusted caller + client key. A key alone never makes
an arbitrary mutation idempotent. See [`../api/idempotency.md`](../api/idempotency.md).
