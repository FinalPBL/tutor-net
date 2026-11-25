# ADR 0005 — Internal gRPC communication and versioned protobuf contracts

## Date

2026-11-11

## Status

Proposed. Owner approval is required before this becomes an operationally accepted decision.

## Context

TutorNET exposes public APIs through the Gateway over HTTPS/REST and publishes asynchronous domain events through Kafka with the transactional Outbox/Inbox capabilities owned by the relevant services. A small number of synchronous internal calls currently use REST, even though their callers need a narrowly defined, strongly typed result from an authoritative service.

The first two calls are:

```text
marketplace-service --ValidateActiveSubjectGrade--> skill-service
profile-service     --GetAccessContext------------> identity-service
```

The Skill domain owns independent Subject and Grade resources. Both have UUID identifiers and lifecycle status. Tutor teaching pairs are user-specific capabilities, not a global Subject–Grade compatibility table; this contract therefore validates existence and status independently and does not invent an association.

Identity's existing access-context response contains `userId`, `roles`, `accountEnabled`, and `version`. Profile currently fails closed for malformed responses, timeouts, and dependency failures and treats a missing account as disabled. Those semantics must remain intact during a transport migration.

## Current REST integration limitations

The Marketplace opportunity flow currently accepts `subjectId` and `gradeId` without a synchronous authoritative check. Invalid references can therefore reach persistence. The existing Profile-to-Identity call is an internal HTTP endpoint protected by a service credential; it has no typed generated contract, and transport/authentication policy is coupled to the HTTP adapter. REST error bodies are also less constrained than a versioned RPC status contract.

This ADR defines the contract and security boundary only. C02-C05 will implement servers and clients after their dependency gates. No service source, service POM, database migration, gateway route, or Kafka event is changed by C01.

## Decision

### gRPC architecture

Use private gRPC over Protobuf for selected synchronous service-to-service calls. The canonical source is [`contracts/proto/`](../../contracts/proto/), with versioned packages `tutornet.skill.v1` and `tutornet.identity.v1`. Public callers continue to use HTTPS/REST. Kafka remains the mechanism for asynchronous domain events; gRPC must not replace it.

### Service dependency graph

```text
marketplace-service -> skill-service
  ValidateActiveSubjectGrade(subject_id, grade_id)

profile-service -> identity-service
  GetAccessContext(user_id)
```

The calls are read-only and idempotent. There is no Subject–Grade association check in C01.

### Protobuf versioning

The packages and Java packages are stable and major-versioned:

| Package | Java package | Service | Method |
| --- | --- | --- | --- |
| `tutornet.skill.v1` | `com.tutornet.contracts.skill.v1` | `SkillValidationService` | `ValidateActiveSubjectGrade` |
| `tutornet.identity.v1` | `com.tutornet.contracts.identity.v1` | `IdentityAccessService` | `GetAccessContext` |

UUIDs are represented consistently as canonical lowercase UUID strings. Field numbers and names are never reused after removal; removed values must be reserved. Compatible fields may be appended only when their absence has safe semantics. Breaking changes require a new major package, such as `tutornet.skill.v2`. Unknown fields must remain safely ignorable. Future enums must use an explicit `*_UNSPECIFIED` zero value and append-only evolution.

### Contract schemas

`ValidateActiveSubjectGrade` accepts `subject_id` and `grade_id` and returns `google.protobuf.Empty` on success. Successful completion itself means both resources exist and are `ACTIVE`; invalid references are never represented by a successful response. The method does not return or infer compatibility between the two resources. A scoped Buf lint exception documents the intentional use of the well-known Empty response instead of a redundant method-derived response message.

`GetAccessContext` accepts `user_id`. Its response preserves Identity's existing semantics: `user_id`, repeated `roles`, `account_enabled`, and nonnegative `version`. Identity remains authoritative for account lifecycle and role membership; Profile does not trust caller-supplied roles or make Identity authorization decisions locally.

### Status and error semantics

Servers return canonical gRPC statuses. Details may use typed protobuf error details in a later compatible addition, but the status code is the required machine-readable contract.

| Situation | gRPC status | Consumer behavior |
| --- | --- | --- |
| Malformed or missing UUID text | `INVALID_ARGUMENT` | Reject request; Marketplace maps to HTTP 422; Profile denies the request without granting access. |
| Subject or grade not found | `NOT_FOUND` | Marketplace maps to HTTP 422 and performs no opportunity write. Identity returns the existing disabled-account semantics to Profile. |
| Subject or grade not `ACTIVE` | `FAILED_PRECONDITION` | Marketplace maps to HTTP 422 and performs no opportunity write. |
| Missing, expired, untrusted, or SAN-invalid mTLS certificate | TLS handshake or transport failure; no guaranteed gRPC status because the RPC stream may never be established | Fail closed; do not fall back to application credentials. |
| RPC-level authentication credentials rejected after transport establishment | `UNAUTHENTICATED` | Reject the call and fail closed. |
| Authenticated service identity but unauthorized method | `PERMISSION_DENIED` | Deny and record an authorization failure. |
| Server/dependency unavailable | `UNAVAILABLE` | Fail closed; normally map to HTTP 503. No partial opportunity write. |
| Bounded call deadline exceeded | `DEADLINE_EXCEEDED` | Fail closed; normally map to HTTP 503. |

Identity returns `NOT_FOUND` for a nonexistent account, which Profile treats as a disabled access context. Invalid response shape, `UNAVAILABLE`, and `DEADLINE_EXCEEDED` remain dependency failures and never grant access.

### Service identity and authorization

Production internal RPCs require mTLS. Each service has an independently verifiable certificate identity, preferably a URI SAN such as `spiffe://tutornet/marketplace-service`; the exact issuer integration remains an operational deployment decision. Caller metadata, user input, JWT claims, and service names in request bodies are not proof of service identity.

| Caller | Server | Allowed method |
| --- | --- | --- |
| `marketplace-service` | `skill-service` | `ValidateActiveSubjectGrade` |
| `profile-service` | `identity-service` | `GetAccessContext` |
| Any other identity | Either server | None |

Unknown identities, wildcard access, and unauthorized methods are denied. User bearer tokens are not used as service authentication. Long-lived static API keys are not a production authentication mechanism. An additional short-lived internal JWT may be introduced only under a follow-up ADR if application-level scopes are genuinely required; it must not replace mTLS.

### TLS, mTLS, and network isolation

Production listeners are private-only and accept TLS 1.3 where supported, with mutual certificate authentication against a trusted internal CA. The CA/workload identity system issues short-lived certificates with the service identity in the SAN/URI. Rotation is overlapping: issue the replacement, distribute the updated trust bundle, reload clients/servers, verify the new certificate, then retire the old certificate. Expired, revoked, issuer-invalid, hostname/SAN-invalid, or untrusted certificates fail closed. Trust bundles are managed as deployment secrets/configuration, never committed to this repository.

Service discovery uses private Kubernetes DNS and a private gRPC listener; the public API Gateway never exposes these methods. Network policy allows only the caller/server pairs in the authorization matrix. Readiness must include the private listener and certificate/trust configuration. Servers drain existing calls, reject new calls, and complete bounded graceful shutdown within the service shutdown budget.

### Deadlines, cancellation, retries, and error handling

Every client call supplies a bounded deadline and propagates the incoming trace context/deadline where present. Existing HTTP defaults provide the initial budget: 2 seconds connect and 5 seconds read; Profile's local tests use 1 second connect and 2 seconds read. C02-C05 should select a per-RPC deadline no greater than the existing read budget and make it explicit in configuration. No indefinite wait is permitted.

Cancellation propagates from the caller to the server and stops work when safe. Because both initial RPCs are read-only and idempotent, clients may retry only transient `UNAVAILABLE` and, where the deadline budget permits, `DEADLINE_EXCEEDED`, with exponential backoff and jitter, at most two retries. Do not retry `INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION`, `PERMISSION_DENIED`, or `UNAUTHENTICATED`. A future non-idempotent RPC must declare its retry safety before retries are enabled. A circuit breaker may open after a service-specific failure threshold, but it must fail closed and must not convert authorization or validation failures into retries.

### Tracing and observability

OpenTelemetry trace context is propagated through standard gRPC metadata. Logs include the normalized gRPC method name, status, duration, caller service identity, trace ID, and correlation ID when available. Metrics cover client/server duration, request count, status code, unavailable calls, deadline exceeded calls, and certificate/authentication failures. User IDs, subject IDs, grade IDs, credentials, private keys, certificates' private material, JWT secrets, SASL credentials, and sensitive payloads are not logged or used as high-cardinality metric labels.

### Code generation and CI

The reproducible toolchain is Buf CLI `1.47.2`, Java protobuf plugin `buf.build/protocolbuffers/java:v28.3`, gRPC Java plugin `buf.build/grpc/java:v1.68.1`, and Maven Dependency Plugin `3.7.0` for the Java smoke check. CI runs Buf lint, breaking-change detection against the actual PR base or push predecessor, deterministic Java generation, and a Java 21 compilation smoke test with protobuf `4.28.3`, gRPC Java `1.68.1`, and `javax.annotation-api:1.3.2`. Pull requests and pushes that change the ADR are included in the workflow path filters. Manual dispatch skips breaking comparison with an explicit notice because it has no unambiguous predecessor; lint, generation, and compilation still run. Generated sources are placed under `contracts/proto/target/generated-sources` and are not committed.

Local commands are documented in [`contracts/proto/README.md`](../../contracts/proto/README.md). The workflow is [`grpc-contracts.yml`](../../.github/workflows/grpc-contracts.yml). The four existing services are independent Maven builds whose Dockerfiles consume only their service JARs. C02-C05 will therefore generate stubs from this canonical source during each service build into service-owned `target/generated-sources`, then package them in the service JAR. No dedicated contracts artifact, shared business-domain model, or service Maven change is introduced by C01; service-owned build integration is an explicit dependency of C02-C05.

### Backward compatibility, rollout, and rollback

Additive changes are deployed in a reader-first compatible sequence: publish the compatible contract, deploy servers that support old and new clients, then deploy clients. Breaking changes require a new major package and parallel server/client support until all consumers migrate. Rollback returns clients to the previous contract version while the server still supports it. A new field is not used until all required readers are deployed. Contract removal requires evidence that no consumer remains and a follow-up ADR or versioned cleanup decision.

## Consequences

Positive consequences include typed method and message contracts, deterministic compatibility checks, explicit service authorization, and fail-closed error handling. The system gains certificate lifecycle and private-network operational requirements, generated-code dependency management, and coordinated rollout work. gRPC does not provide transactional coordination across services; opportunity persistence and Kafka event delivery remain service-owned concerns.

## Unresolved decisions

- Select the production internal CA/SPIFFE issuer and certificate reload mechanism.
- Confirm private listener ports, Kubernetes NetworkPolicies, and service-account-to-certificate binding during C02-C05 deployment design.
- Confirm per-RPC deadline values and circuit-breaker thresholds against measured service SLOs.
- Decide whether application-level internal JWT claims are needed; mTLS remains mandatory regardless.
- Obtain owner approval before changing this ADR from Proposed to Accepted.
