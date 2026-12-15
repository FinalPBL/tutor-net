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

Profile owns the Gateway-facing `POST /api/v1/client-logs/batch`. The Gateway
relays a validated Identity access token. Profile must run in JWT mode with
`CLIENT_LOGGING_ENABLED=true`. The actor used for rate limiting comes from the
validated JWT subject. Service-local routes outside Profile retain their own
configuration and callers.

Send JSON with an `events` array of 1 to 100 non-null objects. Each event requires
`level` (up to 16 characters) and `message` (up to 1024 characters). Optional
fields are `timestamp` (ISO-8601 instant), `action` (up to 80 characters), and
`metadata` (an object with up to 20 entries). Free text should contain no secrets
or personal data. Profile strips control characters and redacts sensitive
metadata keys, including nested keys, before writing structured client events.
It queues log work in-process and has no database persistence or delivery receipt.

Successful scheduling returns empty `202`. Errors use RFC 9457. Invalid JSON,
empty or invalid events, and batches over the DTO maximum return `400`.
A missing or invalid bearer token returns `401` in JWT mode. `413` applies to
the configured body ceiling (524288 bytes by default, including chunked bodies)
and to a configured event ceiling below 100. The service-local per-actor
limiter defaults to 100 requests per minute and returns `429` when exhausted.
The Gateway enforces its own distributed quota separately.
