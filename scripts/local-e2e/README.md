# TutorNET local real-data E2E

This lane is loopback-only and uses the current local integration dependencies. It never accepts cloud endpoints, production profiles, cloud credentials, or credentials in the fixture manifest.

## Planned local bindings

`local-binding-catalog.json` is the factual catalog. Identity is `127.0.0.1:48080`, Profile is `127.0.0.1:48083`, and Gateway is `127.0.0.1:48589`. The dependency ports are the isolated Become-a-Tutor compose override: PostgreSQL `46432/46433`, Kafka `49094`, Redis `46379`, Silo `49000`, and Mailpit `41025`. `planned` is not evidence that a process is running; the runner promotes checks only from observed responses.

## Commands

```powershell
$env:TUTORNET_LOCAL_LEARNER_PASSWORD = '<local-only value>'
$env:TUTORNET_LOCAL_TUTOR_PASSWORD = '<local-only value>'
.\scripts\local-e2e\seed-local-e2e.ps1 -GatewayUrl http://127.0.0.1:48589 -SeedFile .\scripts\local-e2e\fixture-manifest.json -Profile local -Execute
.\scripts\local-e2e\run-local-e2e.ps1 -GatewayUrl http://127.0.0.1:48589 -SeedFile .\scripts\local-e2e\fixture-manifest.json -Profile local -ExecuteSeed -ResultsFile .\scripts\local-e2e\.state\local-e2e-results.json
```

`start-local-dependencies.ps1` is the non-destructive entrypoint for the existing Identity/Profile E2E compose files. It validates the merged compose model before `up`; use `-WhatIf` to inspect the plan without starting containers. It never runs `down`, removes volumes, or changes compose data.

The manifest contains deterministic fixture keys and `@example.test` accounts only. Passwords are environment-only. Seed state stores IDs and fixture ownership, is idempotent on rerun, and does not delete accounts. Cleanup is intentionally fail-closed until a service contract supplies an explicit owned-resource delete path.

Results use `tutornet.local-e2e.results.v1` with `PASS`, `FAIL`, or `BLOCKED`, per-check method/path, expected/actual status, table/entity, persistence, event, UI evidence, and source SHA. Readiness, HTTP status alone, or a rendered page never upgrades a persistence E2E check to PASS.

## Current substrate diagnosis

On 2026-12-04, Docker Desktop 4.97.0 / Docker CLI 29.9.2 failed both bounded recovery cycles. WSL `Ubuntu-24.04` and `docker-desktop` remained stopped. Sanitized Desktop logs identify the WSL data disk `/dev/sde` as unusable/no device or address; VM logs also contain virtual-disk I/O on `/dev/sdc`. Owner action is required to inspect/repair Docker Desktop's existing WSL data/swap disk or host virtualization/storage. Do not reset, unregister, prune, delete volumes, repair the VHDX in-place, or reboot as part of this lane.
