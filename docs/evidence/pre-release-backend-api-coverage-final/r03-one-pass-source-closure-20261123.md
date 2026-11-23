# TutorNET R03 One-Pass Source Closure — 2026-11-23

## Scope

This receipt records the additional bounded work completed against source head
`9480ec731cdc78c386a472aaaf94802483749747`. The existing R03 worktree was
dirty and detached before this pass; unrelated changes and the existing shared
runtime were preserved.

No Gmail message was sent, no AWS resource was created, no Docker volume from
the existing R03 project was removed, and no hosted CI job was started.

## P0 Identity role-permission closure

The two remaining Identity P0 mutations were executed in a fresh disposable
Compose project with loopback-only ports and a new Identity PostgreSQL volume:

- fixture: `tutornet-r03-final-01-p0-role-clone-20261123`
- source head: `9480ec731cdc78c386a472aaaf94802483749747`
- missing bearer token: `401 PASS`
- verified non-ADMIN actor: `403 PASS`
- role-permission grant: `204 PASS`; database count `1`; grant audit count `1`
- role-permission revoke: `204 PASS`; database count `0`; revoke audit count `1`
- cleanup: synthetic users, role, permission, and audit fixture removed
- remaining ADMIN assignments: `0`
- secrets emitted in the sanitized receipt: `false`

The machine-readable receipt is
`r03-final-01-p0-role-clone-receipt-v1.json`.

## P1 Profile ADMIN operations

The four Profile ADMIN operations remain **CURRENT_NOT_REPROVEN** in this
pass. A new isolated Profile fixture was not started because the host was
already under native-memory pressure from the preserved five-JVM R03 runtime;
the safe choice was to avoid adding another application JVM or touching the
shared project. The prior evidence remains historical/blocked and was not
promoted to PASS.

The affected operation IDs are:

- `profile-service-get-api-v1-admin-certificates-id`
- `profile-service-get-api-v1-admin-profiles-userid`
- `profile-service-post-api-v1-admin-certificates-id-verification`
- `profile-service-post-api-v1-admin-tutors-userid-verification`

## Security and runtime disposition

- Current R03 Trivy evidence remains `0 HIGH`, `0 CRITICAL`, `58 MEDIUM`,
  `27 LOW`, and `3 UNKNOWN` across `88` deduplicated package/CVE rows
  (`162` per-image occurrences). The residual rows still require owner
  disposition or compatible remediation; this pass did not silently approve
  them.
- Docker application `HEALTHCHECK` remains `CURRENT_NOT_REPROVEN`; the
  existing evidence proves host-JVM readiness, not a fresh application
  container transition.
- Current direct gRPC mTLS remains `CURRENT_NOT_REPROVEN`; historical Java/gRPC
  evidence is retained and the earlier Windows PEM probe failed during client
  credential loading before handshake.
- Local Mailpit registration/reset lifecycle evidence remains valid. Current
  external Gmail delivery-to-consumption correlation remains open; no external
  send was performed.
- NOT_QUEUED reconciliation remains recorded in the existing owner ledger; no
  unsupported row was promoted to PASS.

## Release decision

R03 is **OWNER_ACTION_REQUIRED**, not `RELEASE_GO`. Remaining owner gates are
the four Profile ADMIN cases, Trivy row dispositions, Docker HEALTHCHECK scope,
mTLS scope, Gmail correlation scope, and the outstanding NOT_QUEUED decisions.
