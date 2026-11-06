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

The current service-owned draft is [Profile OpenAPI](https://github.com/FinalPBL/tutor-net/blob/96120a6/services/profile-service/docs/openapi.json). It describes the converted service, not the original v2 error envelope. Acceptance is tracked in [verification](https://github.com/FinalPBL/tutor-net/blob/96120a6/services/profile-service/docs/profile/verification.md).

Profile implementation is excluded from `feat/identity-service`; the links above reference its historical snapshot before removal.
