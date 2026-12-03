# A04 Identity → Kafka → Profile E2E

This harness proves the real cross-service lifecycle from Identity registration through Profile onboarding. It uses two independently built Spring Boot JARs as host JVM processes, a real Kafka broker, separate PostgreSQL databases, Mailpit, and the digest-pinned PGSTY Silo S3-compatible server. No service source or production defaults are modified.

## Run on Windows

From this directory:

```powershell
.\run.ps1
```

The runner builds both services, generates ephemeral RSA keys and a machine credential, starts isolated dependencies with loopback-only ports, waits for both application health endpoints, runs the Python suite, writes JUnit XML and service logs under `artifacts/`, and always tears down the Compose project. It never logs credentials or tokens.

## Scenario coverage

The suite covers real registration/mail verification/login/JWKS validation, transactional outbox persistence and publication, Profile `PENDING` creation, real JWT onboarding completion, legacy event compatibility and replay idempotency, invalid-event DLT routing, unauthenticated access, pending-profile public visibility, Profile database outage/redrive, Profile JVM restart, and cross-service Kafka outage/recovery. Kafka and database failure scenarios are controlled by the same isolated Compose project and must not be enabled against shared infrastructure.

The chosen loopback layout is intentional: `HttpIdentityClient` permits HTTP only for loopback URLs, so the Profile JVM can validate the production guard while calling the actual Identity JVM on `127.0.0.1:18080`.

Silo preserves the Profile service’s existing `MINIO_*` configuration and S3 wire contract. Its container healthcheck is the native `silo healthcheck ready` command. The completed-profile path also uploads, reads through a presigned URL, and deletes an avatar, exercising Profile’s Minio Java SDK client against the real S3 server.

The original local evidence remains under `artifacts/`. CI uploads only the explicitly sanitized `artifacts/ci-safe/` allowlist. Generated RSA keys, JARs, credentials, access tokens, and refresh tokens are never copied into that directory. If Identity or Profile misses its startup health check, CI includes `evidence/startup-diagnostics.json` with the failed component, startup markers, exception class names, and filtered stack frames. It excludes exception messages and raw startup logs. The run still fails when JUnit was never produced; the diagnostic does not create or imply test results.
