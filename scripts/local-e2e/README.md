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

## Authenticated local AI Matching

The PowerShell 7 runner `run-ai-matching-local.ps1` uses the existing Identity
register, Mailpit verification and login flow with a dedicated synthetic learner
in `ai-matching-fixture.json`. It does not start services or enable routes.
Before executing, bring up the approved isolated Gateway, Identity, Mailpit,
Marketplace, Search, Matching and pinned local E5 worker. The local Gateway must
expose the reviewed auth, JWKS, Search, Marketplace create/read/cancel, and
Matching routes. Set the synthetic learner password in
`TUTORNET_LOCAL_LEARNER_PASSWORD` and use a dedicated local seed state file.

Authorize and isolate the fixture's Search projection for a synthetic subject and
grade. Keep that candidate pool fixed from preflight through Matching. The
preflight and Matching open separate Search snapshots, so a successful preflight
alone does not establish which candidates Matching saw. Pass
`-ConfirmIsolatedCandidatePool` only after verifying that isolation.
The two visible tutors must have the exact names and bios in
`ai-matching-fixture.json`. Pass their UUIDs in the manifest's expected semantic
order, Mathematics then Piano, which must differ from tutor-ID order. The
runner requires an exact frozen total of two and a terminal null cursor on the
first Search snapshot response. It rejects extra tutors and any changed name
or bio before calling Matching. Search must have the cursor key and PIT
permissions, and the local Gateway must expose the reviewed authenticated
snapshot route. Disable optional follow priority for this fixture.

```powershell
$journey = @{
    SubjectId = $fixtureSubjectId
    GradeId = $fixtureGradeId
    ExpectedTutorOrder = $expectedTutorIds
    StateFile = $isolatedSeedStateFile
}
.\scripts\local-e2e\run-ai-matching-local.ps1 @journey
.\scripts\local-e2e\run-ai-matching-local.ps1 @journey -Execute -ConfirmIsolatedCandidatePool
```

The first command checks inputs without making requests or writing seed state.
The executable path must observe Gateway rejection without a token and then use
a token issued by real Identity. It creates a synthetic opportunity, reads back
its owner, checks Matching's pinned E5 revision and ranked positions, and
cancels the opportunity through Marketplace. It prints only the result status,
candidate count, revision and cancellation state. The synthetic account remains
owned by the existing local seed fixture. Add `-ReuseSeed` on later runs with
the same verified learner and owned seed state. That option still requires a
fresh login through Identity. No Qwen or browser acceptance is
inferred from this API run.
