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
| New scoped key | downstream operation runs; response status, body, and media type are stored |
| Same scope/caller/key/fingerprint after completion | stored status/body/media type replayed |
| Same scope/caller/key/fingerprint while executing | RFC 9457 `409` `IDEMPOTENCY_IN_PROGRESS` |
| Same scope/caller/key with different fingerprint | RFC 9457 `409` `IDEMPOTENCY_CONFLICT`; mutation is not re-executed |
| Expired record | reclaimed according to `platform.idempotency.ttl` |
| Body over `platform.idempotency.max-body-bytes` | RFC 9457 `413` `IDEMPOTENCY_BODY_TOO_LARGE` |

DB uniqueness `UNIQUE(operation_scope, caller_scope, idempotency_key)` is the concurrency
authority. Do not add Redis or distributed locks. The response contract intentionally does
not promise arbitrary response-header replay and does not add an `Idempotency-Replayed` header.

## Response lifecycle

The filter buffers at most `platform.idempotency.max-response-bytes`. A bounded synchronous
response is completed in the store after the downstream transaction returns and before the
captured bytes are delivered to the client. A delivery failure therefore does not strand a
successful mutation in `IN_PROGRESS`, and a retry can replay the stored outcome.

Jackson and other message converters may flush their output stream while serializing. Such an
ordinary low-level flush remains capture-local while the response is bounded; it does not by
itself opt the response out of replay. `HttpServletResponse.flushBuffer()`, `sendError`,
`sendRedirect`, an asynchronous request, or crossing the configured response limit transitions
the wrapper out of replay capture and no successful replay is stored. `sendError` and
buffer-clearing redirects discard superseded bytes, including pending writer data, and leave
replacement bodies to the container. All Servlet 6.1 redirect overloads are handled. A redirect
with `clearBuffer=false` stages its retained body once in a bounded servlet buffer before the
container sets the redirect status/Location; the container recalculates Content-Length. Terminal
error/redirect responses are never flushed again by filter completion. Operations on an already
committed response retain the container's normal exception behavior. Streaming and async
endpoints must not be annotated with `@IdempotentOperation`; their record remains `IN_PROGRESS`
until normal TTL reclamation because no bounded final outcome is available. The filter never
buffers beyond the configured maximum.

## Configuration and migration

- `platform.idempotency.enabled` (default `false`)
- `platform.idempotency.ttl` (default `24h`)
- `platform.idempotency.max-body-bytes` (default `262144`)
- `platform.idempotency.max-response-bytes` (default `262144`)
- `db/migration/optional/idempotency/V1__create_idempotency_table.sql` provisions `platform_idempotency_record` table only when `platform.idempotency.enabled=true`.

## Idempotency is not optimistic concurrency

`Idempotency-Key` prevents duplicate execution of a retry. `ETag` is returned by a server
resource representation. `If-Match` and, where appropriate, `If-None-Match` are client request
preconditions for optimistic concurrency. A stale `If-Match` is `412`; a missing required
precondition is `428`. The template's `VersionEtag` utility is reusable but not wired to a
generic controller because aggregate version ownership is service-specific.

## Tests

See `IdempotencyFilterTest`, `IdempotencyMvcIntegrationTest`, `IdempotencyServletResponseTest`,
and `IdempotencyStoreTest` for
opt-in, real Jackson 3 serialization/replay, scope, client-disconnect ordering, explicit
commit/async policy, real Tomcat error/redirect lifecycle, servlet writer/stream rules, size
boundaries, expiry, and concurrent claims.
