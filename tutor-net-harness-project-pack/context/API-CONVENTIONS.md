# Tutor Net Backend — REST API Conventions

## Protocol

Use HTTP semantics intentionally. Do not wrap every successful response in a
custom `BaseResponse<T>`.

Base API prefix:

    /api/v1

JSON field naming:

    camelCase

Server time:

    UTC

Public timestamps:

    ISO-8601 / RFC 3339 compatible representation

## Success responses

Use status codes and headers to express protocol semantics.

Examples:

- 200 OK for successful retrieval
- 201 Created + Location for resource creation
- 204 No Content when a successful command has no representation to return

Do not duplicate HTTP status or a constant `success: true` field in every body.

## Errors

Use RFC 9457 Problem Details and:

    Content-Type: application/problem+json

Core members:

- type
- title
- status
- detail
- instance

Tutor Net extensions may include:

- code
- requestId / traceId
- errors

Stable machine behavior must depend on `code`, not human-readable `detail`.

Never expose:

- Java stack traces
- SQL details
- Redis internals
- token values
- secrets
- infrastructure exception messages

## Validation

Use centralized request validation and centralized exception translation.
Controllers must not manually repeat generic input validation.

Domain invariants remain domain responsibilities.

## Concurrency

For mutable resources where lost updates matter:

- use optimistic persistence versioning;
- emit ETag;
- require If-Match on appropriate update operations;
- missing required If-Match -> 428 Precondition Required;
- stale If-Match -> 412 Precondition Failed.

Do not apply ETag mechanically to every command endpoint.

## Pagination

Resource collections use a consistent pagination contract.

Feed/timeline style features should prefer cursor pagination when later
implemented.

## Controllers

Controllers translate HTTP to/from application use cases.

Controllers must not:

- contain domain business rules;
- call persistence repositories directly;
- know JPA entities;
- leak infrastructure exceptions.
