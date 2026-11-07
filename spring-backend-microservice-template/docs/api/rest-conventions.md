# REST Conventions

## Controllers Are Thin Inbound Adapters

### RULE
A REST controller accepts/validates HTTP input, invokes an inbound application port, and maps its result to HTTP. It does not own business logic or persistence.

### BAD SHAPE
```
Controller → JpaRepository
Controller → KafkaTemplate
Controller → business rule branches
```

### CORRECT SHAPE
```
Controller → Inbound Port → Application Use Case → Outbound Port → Adapter
```

### HOW ENFORCED
`CleanArchitectureTest.controllersLiveInInboundWebAdapter()` and adapter isolation tests.

## Validation
- Use Jakarta Bean Validation annotations on inbound request DTOs.
- Validation errors are converted to RFC 9457 ProblemDetail by `GlobalExceptionHandler`.
- Validate request DTOs at controller boundaries with `@Valid`.
- For operations that need retry-safe mutation semantics, opt in explicitly with
  `@IdempotentOperation("stable-operation-scope")` and require the `Idempotency-Key` header;
  the header alone does not make an arbitrary endpoint idempotent.

## ETags / Optimistic Concurrency
`VersionEtag` is **FOUNDATION_ONLY**: it generates strong numeric ETags and validates `If-Match`, while each service owns aggregate version semantics and controller response wiring.
- The server normally returns `ETag` in a resource response.
- The client sends `If-Match` for an update where lost updates matter; `If-None-Match` is a separate conditional request precondition where appropriate.
- `VersionEtag.requireMatch(ifMatch, currentVersion)` throws `PreconditionRequiredException` for a missing required precondition and `PreconditionFailedException` for a stale value. `GlobalExceptionHandler` maps them to RFC 9457 `428` and `412` respectively.
- Do not confuse this with `Idempotency-Key`: idempotency prevents duplicate retry execution; an ETag/precondition guards concurrent state changes.

## HTTP Status Guidance
| Case | Status |
|---|---|
| New resource created | 201 Created |
| Async accepted | 202 Accepted |
| Validation failure | 400 Bad Request |
| Unauthenticated | 401 Unauthorized |
| Unauthorized | 403 Forbidden |
| Idempotency conflict / in progress | 409 Conflict |
| ETag stale | 412 Precondition Failed |
| Payload exceeds endpoint limit | 413 Payload Too Large |
| Rate limited | 429 Too Many Requests |

## Client Log Endpoint
`POST /api/v1/client-logs/batch` enforces:
- 100 entries maximum (`@Size(max=100)`)
- endpoint-local 512KiB default request-body ceiling (524,288 bytes) checked before MVC/Jackson for both declared and unknown/chunked body lengths
- local minute-window rate limiting preferring authenticated actor ID, falling back to the controller's remote-address value (null when absent/blank), which the limiter maps to `anonymous` (default `rate-limit-per-minute=100`); this is endpoint-local, not a general API rate-limit policy
- nullable `timestamp`, `action`, and `metadata` fields; `message` is required and capped at 1024 characters by the DTO
- RFC 9457 errors for application-level rejection

The inbound filter buffers only this endpoint's bounded body and preserves it for MVC. Accepted batches are processed asynchronously by the ingestion service, which sanitizes text/metadata and adds server `serviceName` and `environment` metadata. Do not assume `getRemoteAddr()` identifies the original client behind arbitrary proxies; configure trusted proxy forwarding at deployment level and never trust raw `X-Forwarded-For` application input.
