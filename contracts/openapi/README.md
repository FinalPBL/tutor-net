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

[Identity Service](identity-service/README.md) publishes v2 (email-first registration)
and retains v1 as a historical migration reference.

## Profile Service conversion

The current service-owned draft is [Profile OpenAPI](../../services/profile-service/docs/openapi.json). It describes the converted service, not the original v2 error envelope. Acceptance is tracked in [verification](../../services/profile-service/docs/profile/verification.md).
