# TutorNET Architecture Decision Records (ADR)

This directory is the **repository source of truth for the historical Git ADR files**. Every status below is scoped to the exact decision and implementation phase described by its file; a decision to implement source code does **not** authorize deployment, AWS spending, service activation, or release.

> **Review baseline:** `dev@c47be113277902c001b1d8d9df90258d1100ae7a` (2026-12-04). The file and its status statements must be rechecked against later ADR edits or merged implementation changes before a new release assessment.

## Canonical index (full paths disambiguate reused numbers)

| ADR path | Subject | Recorded decision status | Release/runtime boundary |
| --- | --- | --- | --- |
| [0001-profile-template-conversion.md](0001-profile-template-conversion.md) | Profile service migration to TutorNET platform | Accepted for local service conversion (2026-09-22) | Does not prove current end-to-end or production acceptance |
| [0002-identity-first-party-authentication.md](0002-identity-first-party-authentication.md) | Identity-owned first-party authentication | Accepted by owner (2026-10-13) | A signed JWT does not imply immediate revocation across all downstream services |
| [0002-spring-cloud-api-gateway.md](0002-spring-cloud-api-gateway.md) | Spring Cloud Gateway WebFlux | Accepted for **Phase 1 source implementation** (2026-11-07) | Effective public routes and live activation remain separately gated |
| [0002-vm3-stateful-runtime-ownership.md](0002-vm3-stateful-runtime-ownership.md) | VM3 stateful/runtime ownership | Proposed / Phase 1 source-only | Owner/operator approval needed before Phase 2 deployment |
| [0003-identity-account-management-and-profile-access.md](0003-identity-account-management-and-profile-access.md) | Identity account operations and Profile access context | Implementation decision for authorized 24-operation scope (2026-10-19) | Later Identity security/email semantics are refined by ADR 0004; no global JWT revocation implied |
| [0004-identity-security-and-delivery-hardening.md](0004-identity-security-and-delivery-hardening.md) | Identity security and mail hardening | Accepted for Identity implementation (2026-11-04) | Identity's session check applies to Identity, not every JWT-consuming service |
| [0005-internal-grpc-communication.md](0005-internal-grpc-communication.md) | Selected internal gRPC/mTLS contracts | Proposed (2026-11-11) | Implementation source can exist while formal operational approval, TLS and runtime remain OPEN |

**Collision warning:** There are **three different ADR files numbered `0002`**. Never cite or approve an ADR by number alone. Use its complete repository path, an immutable Git SHA and the distinct architectural decision identifier `DEC-xx` in [ARC42 v2.1 §9](https://app.notion.com/p/41fe78a8b85381448f8fc5500883670a). This index does not rename, delete, or retroactively change a historical ADR.

## Decision governance

Record three **independent** dimensions instead of a misleading linear promotion chain:

1. **Decision:** Proposed / Accepted / Rejected / Superseded, with decision-maker, approval date and exact evidence reference when verified.
2. **Implementation:** Planned / Source implemented / Deployed, scoped to a commit and configuration.
3. **Verification:** Not run / Blocked / Fail / Pass, scoped to a particular test run, environment and report.

`Accepted` for a narrow source implementation is not `AWS_GO`. A test class existing in the repository is not a passing integration test. Where a record lacks an approval reference or current runtime evidence, preserve the uncertainty rather than inferring sign-off.

## Pending decisions and proposed ADR work

- Global access-token revocation/freshness across Gateway and business services (the Identity-local session check does not cover all consumers).
- Public Tutor certificate visibility and verification-status policy, signed-URL expiry and post-visibility-change behavior.
- Final internal TLS/gRPC listener and peer identity contract; distinguish HTTP and HTTPS on port 8080.
- Kafka KRaft versus simpler managed/broker alternatives under an approved and dated whole-system cost model.
- Single-node K3s storage topology: gp3 StorageClass/CSI or static EBS PV, IAM, reboot and all-EBS backup coverage.
- PostgreSQL/API invariant boundaries, concurrency/rollback test evidence and complete recovery proof.
- Kubernetes DNS/discovery, event schema/version migration and any new template creation where a new decision is actually required.

These items are **OPEN**, not unimplemented by definition. Check the source and owner sign-off independently; do not create duplicate ADRs solely because this list exists.

## Minimum ADR template for new records

```markdown
# ADR-NNNN: <Title>

Date: YYYY-MM-DD
Decision status: Proposed | Accepted | Rejected | Superseded
Implementation status: Planned | Source implemented | Deployed
Verification status: NOT_RUN | BLOCKED | FAIL | PASS
Owner/approver: <role and verified approval reference, if any>
Source baseline: <immutable Git SHA and relevant config>

## Context and architectural drivers
<Problem, stakeholder, ASR, constraints, alternatives>

## Decision and alternatives
<Chosen or proposed approach, why alternatives were rejected>

## Consequences, risks and trade-offs
<Availability/security/data consistency/cost/operational trade-offs>

## Evidence and falsification
<Code paths + exact test/metric or explicit NOT_RUN>

## Review/revisit conditions
<Owner, triggering change, follow-up action>
```

## Supporting material

- [ARC42 v2.1 §9 — architecture decisions](https://app.notion.com/p/41fe78a8b85381448f8fc5500883670a)
- [Appendix D — verification and engineering delivery workpack](https://app.notion.com/p/41fe78a8b853819a905dfa0a6d5bb65d)
- [Appendix F — claim/argument/evidence and reproducibility](https://app.notion.com/p/41fe78a8b85381489cdff3068b58b813)

**No service code, database schema, security flags, Kubernetes deployments or AWS resources are modified by this index.**
