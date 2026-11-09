# Verification

Run the Maven Wrapper rather than a system Maven installation:

```cmd
.\mvnw.cmd --version
.\mvnw.cmd -U -B -ntp clean verify
```

The build includes unit tests, ArchUnit, Spotless, JaCoCo (minimum 60% instruction coverage),
CycloneDX SBOM generation, and Failsafe integration-test lifecycle execution. The migration
integration test uses `postgres:18-alpine` and is disabled without a usable Docker daemon; report
that condition as `NOT_RUN` with its exact cause.

For final workspace evidence, run the scoped parent-repository commands:

```cmd
git -C D:\tutor-net diff --check -- marketplace-service
git -C D:\tutor-net status --short -- marketplace-service
```

Do not report a clean parent workspace unless those scoped facts establish it.

## API tests (FR-06, Newman)

Black-box tests in `postman/marketplace-fr06.postman_collection.json` call the running service over HTTP.
Folder `00 Chuẩn bị dữ liệu` creates fresh users through Identity's public API (register, confirm the
email through Mailpit, log in; an admin gives one user the TUTOR role), then the `FR-06` folders exercise
`/api/v1/opportunities`.

Start Identity, Mailpit and Marketplace (`SECURITY_MODE=JWT`, `IDENTITY_ISSUER`, `IDENTITY_JWKS_URI`,
`IDENTITY_AUDIENCE` pointing at that Identity), then run:

```sh
CREDENTIALS_FILE=../identity-service/.local/smoke-credentials.json scripts/run-api-tests.sh
```

The script checks the three health endpoints first, keeps every run under 20 minutes, and writes the
Newman log and a JUnit report to `target/api-tests/`. No credential is stored in the repository: the
admin account comes from `ADMIN_EMAIL`/`ADMIN_PASSWORD` or the credentials file, and the test users get a
random password per run (`TEST_PASSWORD` overrides it). Subject and grade ids are random UUIDs because
Marketplace does not check them against the Skill catalog yet (FR06-API-017).
