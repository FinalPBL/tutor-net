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

The source-backed Identity/Profile adapter is `run-identity-profile-local.ps1`. It delegates to the existing `integration-tests/identity-profile-e2e/run.ps1`, `compose.yaml`, and `compose.local-integration.override.yaml`; it does not recreate the harness or count manifest-only entries as seeded. It is non-mutating unless `-Execute` is supplied and refuses execution below its 512 MiB free-space guard:

```powershell
.\scripts\local-e2e\run-identity-profile-local.ps1 -ResultsFile .\scripts\local-e2e\.state\identity-profile-results.json
.\scripts\local-e2e\run-identity-profile-local.ps1 -Execute -ResultsFile .\scripts\local-e2e\.state\identity-profile-results.json
```

The existing harness proves concrete registration/Mailpit verification/login/JWT, Profile PATCH and PostgreSQL readback, Silo avatar PUT/GET/DELETE, outbox/Kafka projection, Kafka outage/replay recovery, and refresh rotation, logout revocation, rejected reuse, and relogin. The adapter maps only those exact pytest methods. Its internal refresh case is `identity-profile:E05`, explicitly mapped to master E01 (Identity auth/refresh/logout); it is not master Scheduling E05. Refresh uses `POST /api/v1/auth/refresh` with the `/api/v1/auth/token/refresh` alias; its response and revocation checks never write token values to evidence. Profile’s stateless JWT limitation after Identity logout remains a documented contract boundary.

The manifest contains deterministic fixture keys and `@example.test` accounts only. Passwords are environment-only. Actual execution registers through Identity, requests and confirms the token captured from local Mailpit, then logs in; it never inserts account/profile SQL. Profile PATCH uses `application/merge-patch+json`. Seed state stores IDs and fixture ownership, is idempotent on rerun, and does not delete accounts. Cleanup is intentionally fail-closed until a service contract supplies an explicit owned-resource delete path. Dry-run/planned entries always report `inserted=0`.

Results use `tutornet.local-e2e.results.v1` with `PASS`, `FAIL`, or `BLOCKED`, per-check method/path, expected/actual status, table/entity, persistence, event, UI evidence, and source SHA. Readiness, HTTP status alone, or a rendered page never upgrades a persistence E2E check to PASS.

## Current substrate diagnosis

On 2026-12-04, Docker Desktop 4.97.0 / Docker CLI 29.9.2 failed two bounded recovery cycles: hidden launch of the existing Desktop executable, then `docker desktop start` (already running), with readiness polling returning `Docker Desktop is unable to start`. That historical failure is superseded for the current diagnosis: the Docker API is currently ready. Read-only namespace proof shows `DockerRootDir=/var/lib/docker`; the actual data mount is `/dev/sdd` at `/mnt/docker-desktop-disk` (also exposed beneath Docker's `/var/lib`), with 1,010,179,833,856 bytes available (~940.8 GiB). The earlier 53.6 MiB figure was `/dev/sde`, the `docker-desktop` OS root, not the Docker data filesystem. The Docker WSL data VHDX is `C:\Users\ASUS-PRO\AppData\Local\Docker\wsl\disk\docker_data.vhdx` (17,310,941,184 bytes, non-sparse and fully allocated) on the C: backing volume; `main\ext4.vhdx` is 100,663,296 bytes. Current C: free space is approximately 185–199 MiB and is the practical sparse-VHDX growth constraint, so full-stack and real PostgreSQL/Testcontainers execution remain blocked even though the Docker data mount is spacious. The single Owner action is to free host storage safely while preserving VHDX files, volumes, and data; no Docker repair is required solely from the historical startup errors. Do not reset, unregister, prune, delete volumes, compact or repair the VHDX in-place, or reboot as part of this lane.

Next unsupported workflows remain explicitly blocked: the 12 non-Identity/Profile service families until owners provide exact local profile/dependency inputs and isolated DB schema names; and browser/UI evidence until W3 has a live Gateway and seeded signed-in account.

## Incremental Skill/Marketplace/Subscription preflight

`service-preflight-manifest.json` and `validate-local-service-preflight.ps1` cover only Skill, Marketplace, and Subscription. The validator reads the checked-in source paths and `/actuator/health` contracts, rejects cloud credentials/database URLs, and requires explicit loopback DB overrides (`TUTORNET_LOCAL_SKILL_DB_URL`, `TUTORNET_LOCAL_MARKETPLACE_DB_URL`, `TUTORNET_LOCAL_SUBSCRIPTION_DB_URL`) instead of accepting the generic shared `service_db` default. Runtime processes must receive the source-backed `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` bindings, plus each service’s exact JWT environment names; the validator never prints values.

```powershell
.\scripts\local-e2e\validate-local-service-preflight.ps1
```

The current plan is intentionally `BLOCKED`, `started=false`, and `routesEnabled=false` until isolated DB credentials/URLs and local JWT configuration are supplied. Skill is the only one with a source-defined local Postgres compose file (`services/skill-service/compose.yaml`, host port 55437); Marketplace and Subscription compose files are placeholders, so no dependencies are invented. This is configuration/preflight evidence, not seeded data or functional E2E.

## Reviewer bootstrap (dry-run only)

`reviewer-bootstrap-local.ps1` prepares a reviewable, fail-closed role proposal. Its
default is `DRY_RUN` with `liveEnabled=false`; it never grants a role, deletes data,
or enables a live path. The protected input must contain only the deterministic
fixture ID, reviewer UUID, `@example.test` email, `createdBy=identity-api`,
`verifiedBy=identity-api`, and an Identity-API role snapshot. Passwords, JWTs,
tokens, secrets, and direct-SQL provenance are rejected. The database contract is
loopback PostgreSQL `identity_e2e`, schema `public`, owner `identity_e2e`.

```powershell
.\scripts\local-e2e\reviewer-bootstrap-local.ps1 `
  -ProtectedInput C:\path\outside\repo\reviewer-fixture.json `
  -IdentityUrl http://127.0.0.1:48080 `
  -DatabaseTarget jdbc:postgresql://127.0.0.1:46432/identity_e2e
```

The output snapshots existing roles and proposes exactly one `ADMIN` grant with
`status=PROPOSED` and `execute=false`. Live mode is intentionally disabled until
an owner explicitly approves it and a source-backed grant API contract is supplied;
no protected ADMIN/TUTOR role is inferred or granted by this script.
