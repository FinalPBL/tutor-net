# REST Idempotency

## Status and activation

The template **provisions** reusable idempotency infrastructure: `IdempotencyFilter`,
`IdempotencyStore`, `IdempotencySupport`, `IdempotencyKey`, `IdempotencyScope`,
`IdempotencyRecordJpaEntity`, and `IdempotencyRecordRepository`.

It is **enabled** when the platform is running. It is **used** only by an MVC operation
explicitly annotated with `@IdempotentOperation("stable-operation-scope")`.

A client merely sending `Idempotency-Key` to an arbitrary `POST`, `PUT`, or `PATCH` does
not opt that endpoint in. Multipart requests are bypassed; do not use the generic filter
for streaming or multipart semantics. Client-log ingestion is deliberately not annotated.

## Identity and fingerprint

The database namespace is:

```text
operation_scope + caller_scope + idempotency_key
```

`operation_scope` is a stable server-defined annotation value. `caller_scope` is derived
from the trusted `CurrentActorProvider` (`actor:<id>` for authenticated callers). `@IdempotentOperation`
requires an authenticated caller scope; unauthenticated requests to an idempotent endpoint return
RFC 9457 `401` `UNAUTHENTICATED_IDEMPOTENT_OPERATION`. Caller scope is never taken from request JSON,
source IP, Authorization token, or client-supplied header identity. Two callers can reuse the same
opaque client key safely, and one caller can reuse a key for different operations.

The fingerprint is a length-prefixed SHA-256 encoding of the stable operation scope, HTTP
method, request URI, raw query string, normalized media type, `If-Match`, `If-None-Match`,
and **exact bounded raw request-body bytes**. No generic JSON canonicalization occurs.
Whitespace, object-property order, null-vs-missing, and numeric representation can therefore
deliberately make bodies different.

Not fingerprint material: `Content-Length`, Authorization/Cookie credentials, User-Agent,
Date, request IDs, or tracing headers (`traceparent`/`tracestate`). Those may change across a
legitimate retry. Relevant optimistic-concurrency preconditions are included because they
change request semantics.

## Results

| Situation | Result |
|---|---|
| New scoped key | downstream operation runs and its full response is forwarded; status/body/media type are stored only if the response body is within `platform.idempotency.max-response-bytes` |
| Same scope/caller/key/fingerprint after completion | stored status/body/media type replayed |
| Same scope/caller/key/fingerprint while executing | RFC 9457 `409` `IDEMPOTENCY_IN_PROGRESS` |
| Same scope/caller/key with different fingerprint | RFC 9457 `409` `IDEMPOTENCY_CONFLICT`; mutation is not re-executed |
| Expired record | reclaimed according to `platform.idempotency.ttl` |
| Body over `platform.idempotency.max-body-bytes` | RFC 9457 `413` `IDEMPOTENCY_BODY_TOO_LARGE` |
| Response body over `platform.idempotency.max-response-bytes` | full response is delivered but not saved for replay; the key remains in progress until expiry, so retries receive `409` until the record can be reclaimed |

DB uniqueness `UNIQUE(operation_scope, caller_scope, idempotency_key)` is the concurrency
authority. Do not add Redis or distributed locks. The response contract intentionally does
not promise arbitrary response-header replay and does not add an `Idempotency-Replayed` header.

## Configuration and migration

- `platform.idempotency.enabled` (default `false`)
- `platform.idempotency.ttl` (default `24h`)
- `platform.idempotency.max-body-bytes` (default `262144`)
- `platform.idempotency.max-response-bytes` (default `262144`)
- `db/migration/optional/idempotency/V100__create_idempotency_table.sql` provisions `platform_idempotency_record` table only when `platform.idempotency.enabled=true`.

## Idempotency is not optimistic concurrency

`Idempotency-Key` prevents duplicate execution of a retry. `ETag` is returned by a server
resource representation. `If-Match` and, where appropriate, `If-None-Match` are client request
preconditions for optimistic concurrency. A stale `If-Match` is `412`; a missing required
precondition is `428`. The template's `VersionEtag` utility is reusable but not wired to a
generic controller because aggregate version ownership is service-specific.

## Tests

See `IdempotencyFilterTest` and `IdempotencyStoreTest` for opt-in, scope, replay, conflict,
raw-body preservation, bounded body, expiry, and concurrent-claim behavior.
