# TutorNET internal protobuf contracts

This directory is the canonical source for versioned, private synchronous service-to-service gRPC contracts. Public clients continue to use HTTPS/REST, and asynchronous domain events continue to use Kafka; these RPCs do not replace either boundary.

## Contract catalog

| Contract | Caller | Server | RPC | Java package |
| --- | --- | --- | --- | --- |
| [`tutornet/skill/v1/skill_validation.proto`](tutornet/skill/v1/skill_validation.proto) | `marketplace-service` | `skill-service` | `ValidateActiveSubjectGrade` | `com.tutornet.contracts.skill.v1` |
| [`tutornet/identity/v1/identity_access_context.proto`](tutornet/identity/v1/identity_access_context.proto) | `profile-service` | `identity-service` | `GetAccessContext` | `com.tutornet.contracts.identity.v1` |

UUIDs use canonical lowercase UUID text on the wire. The RPCs are read-only and idempotent. `ValidateActiveSubjectGrade` returns `google.protobuf.Empty` on success; successful completion itself means that both resources exist and are `ACTIVE`. The RPC has a scoped Buf lint exception because the well-known Empty type intentionally does not follow the method-derived response-name convention. Invalid input, business preconditions, authorization failures, and dependency failures use the gRPC status semantics defined in [`docs/adr/0005-internal-grpc-communication.md`](../../docs/adr/0005-internal-grpc-communication.md).

## Reproducible toolchain

The repository pins the Buf CLI in CI to `1.47.2`. The generation plugins are pinned in [`buf.gen.yaml`](buf.gen.yaml) to `protocolbuffers/java:v28.3` and `grpc/java:v1.68.1`. The Java smoke check pins Maven Dependency Plugin `3.7.0` for `dependency:build-classpath`. Generated Java is written to `target/generated-sources`; generated output is not committed.

From this directory:

```bash
docker run --rm -v "$PWD:/workspace" -w /workspace bufbuild/buf:1.47.2 lint
docker run --rm -v "$PWD:/workspace" -w /workspace bufbuild/buf:1.47.2 generate
docker run --rm -v "$PWD/../..:/workspace" -w /workspace/contracts/proto bufbuild/buf:1.47.2 breaking --against '/workspace/.git#ref=refs/remotes/origin/dev,subdir=contracts/proto'
```

The breaking command assumes the repository root is mounted at `/workspace`, so the Git metadata is `/workspace/.git` and the Buf module is selected with `subdir=contracts/proto`. The workflow uses the actual PR base ref or push predecessor SHA; manual dispatch skips breaking comparison with an explicit notice.

## C02-C05 generated-stub strategy

The four existing services are independent Maven builds. Their Dockerfiles consume only each service's prebuilt JAR, so C01 selects build-time generation from this canonical source rather than a dedicated shared artifact. C02-C05 must add service-owned build integration that runs the pinned Buf generation step before compilation and places the generated Java under that service's `target/generated-sources`. The generated classes are then packaged into the service JAR and require no Dockerfile contract source. No shared business-domain model, entity, or generated artifact is introduced by C01.

Service POM changes and the exact build invocation are deferred to the relevant C02-C05 implementation task; they are an explicit dependency for each gRPC server/client integration.

## Evolution rules

- Never reuse removed field numbers or names; reserve them in the owning message.
- Add only backward-compatible fields. A breaking change requires a new major package such as `tutornet.skill.v2`.
- Preserve unknown-field compatibility and the UUID wire representation.
- Enum values, when introduced, must reserve zero for `*_UNSPECIFIED` and document append-only evolution.
- Do not use `Any` or untyped JSON for ordinary business RPCs.
- Never place credentials, JWT secrets, certificates, or private key material in messages.

Security, deadlines, retries, rollout, and status mappings are defined in the ADR rather than duplicated in generated code.
