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
- endpoint-local 256KB default request-body ceiling (`262,144` bytes) checked before MVC/Jackson for both declared and unknown/chunked body lengths
- per-client/actor rate limiting
- RFC 9457 errors for application-level rejection

The inbound filter buffers only this endpoint's bounded body and preserves it for MVC. Do not assume `getRemoteAddr()` identifies the original client behind arbitrary proxies; configure trusted proxy forwarding at deployment level and never trust raw `X-Forwarded-For` application input.
