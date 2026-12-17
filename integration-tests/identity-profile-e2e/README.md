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

Before the real Profile JVM starts, the runner launches the same JAR without an active profile and requires it to exit at `StartupConfigurationValidator.validateKafkaSecurity` when the harness Kafka protocol is PLAINTEXT. It then starts Profile with the isolated `test` profile, a loopback JWT issuer, explicit JWT security mode, and process-scoped PLAINTEXT Kafka configuration; health must return 200. The test profile changes Kafka and test infrastructure settings, while Profile authentication remains JWT enforced. A sanitized process receipt records these modes and both outcomes without recording the issuer URL, process arguments, environment values, or raw logs. The runner restores its prior Profile-related environment values during cleanup.

Silo's container healthcheck is the native `silo healthcheck ready` command. Before starting Profile, the runner provisions the `a04-profile` bucket with Silo's bundled `mcli` client. It passes the Profile process's configured bucket and the AWS SDK S3 endpoint and test credentials for loopback Silo. The completed-profile path uploads, reads through a presigned URL, and deletes an avatar against the real S3-compatible server.

The original local evidence remains under `artifacts/`. CI uploads only the explicitly sanitized `artifacts/ci-safe/` allowlist. Generated RSA keys, JARs, credentials, access tokens, and refresh tokens are never copied into that directory. If Identity or Profile misses its startup health check, CI includes `evidence/startup-diagnostics.json` with the failed component, startup markers, exception class names, and filtered stack frames. It excludes exception messages and raw startup logs. The run still fails when JUnit was never produced; the diagnostic does not create or imply test results.
