# ProblemDetail (RFC 9457)

## RULE
All REST API errors use Spring's `ProblemDetail`, created through `ApiProblemFactory` and handled by `GlobalExceptionHandler`.

## WHY
RFC 9457 defines a standard shape for HTTP API error responses. A single factory prevents divergent error envelopes and accidental leakage of internal exception details.

## Source Anchors
- `platform/web/error/ApiProblemFactory.java`
- `platform/web/error/GlobalExceptionHandler.java`
- `platform/web/error/FieldViolation.java`
- `platform/security/RestSecurityErrorWriter.java`

## Correct Shape
```java
ProblemDetail problem = problemFactory.create(
    HttpStatus.BAD_REQUEST,
    "validation-failed",
    "Validation Failed",
    "One or more fields are invalid",
    "VALIDATION_FAILED",
    request);
return ResponseEntity.badRequest().body(problem);
```

## Stable Fields
| Field | Meaning |
|---|---|
| `type` | URI-like error category |
| `title` | Safe, stable summary |
| `status` | HTTP status |
| `detail` | Safe client-facing explanation |
| `instance` | Request URI |
| `code` | Stable application-specific code |

## Do Not
- Do not return `{ "error": "..." }` custom envelopes.
- Do not expose stack traces, SQL statements, secrets, or internal class names.
- Do not write error responses directly from controllers unless invoking the factory.

## Tests
- `ApiProblemFactoryTest`
- `GlobalExceptionHandlerTest`
- `RestSecurityErrorWriterTest`
