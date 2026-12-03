# contracts/openapi/

REST API contracts for TutorNET services.

## Purpose

This directory holds OpenAPI (Swagger) specifications for TutorNET services where:
- A contract-first design process is used
- A stable, versionable REST interface is published for consumer use
- Client code generation from a canonical spec is required

## Conventions

- One directory per service: `openapi/<service-name>/`
- Version files: `<service-name>-v<N>.yaml`
- Breaking changes: bump version, keep old version file until all consumers migrate

## Current State

No OpenAPI contracts have been published yet.
Populate this directory when the first stable service API is ready for publication.

## Profile Service conversion

The current service-owned draft is [Profile OpenAPI](../../services/profile-service/docs/openapi.json). It describes the converted service, not the original v2 error envelope. Acceptance is tracked in [verification](../../services/profile-service/docs/profile/verification.md).

## Search Service v1 — draft for review

[Search API contract](search-service/README.md) explains query semantics, ownership,
source-document traceability and unresolved owner gaps. The machine-readable
[OpenAPI 3.1 specification](search-service/search-service-v1.yaml) records the current
Search HTTP interface; owner snapshot/export proposals are not approved by this draft.
