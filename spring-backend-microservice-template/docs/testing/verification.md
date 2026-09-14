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
git -C D:\tutor-net diff --check -- spring-backend-microservice-template
git -C D:\tutor-net status --short -- spring-backend-microservice-template
```

Do not report a clean parent workspace unless those scoped facts establish it.
