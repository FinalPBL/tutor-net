# Local multi-service environment (macOS)

Runs the real Identity, Kafka and Profile behind one `VITE_API_URL`, using no mocks and no
fixture users. This is a development environment only; production goes through the API
Gateway. Verified on 2026-11-24.

```
Browser → Vite :5173 (/api proxy) → local edge 127.0.0.1:8090 ─┬→ Identity :8081 ──Kafka :59094──┐
                                                               └→ Profile  :8083 ←────────────────┘
```

## 1. Profile dependencies

From `services/profile-service`, using the service's own compose without the WireMock
`identity` container:

```bash
docker compose up -d --wait postgres kafka
```

- **S3 storage:** the compose `minio/minio` image can no longer be pulled ([BE-015]).
  Use the S3-compatible image that A04 pins, with the same loopback ports and local
  credentials:
  ```bash
  docker run -d --name tutornet-profile-local-s3 -p 127.0.0.1:59100:9000 -p 127.0.0.1:59101:9001 \
    -e MINIO_ROOT_USER=profile-template-local -e MINIO_ROOT_PASSWORD=local-only-minio-password \
    -v tutornet-profile-local-s3-data:/data \
    docker.io/pgsty/silo@sha256:08ce1505b5eacefbad1ca07159b242b9ce045a11c2817e3bc257b25f77bbc02d \
    server /data --console-address :9001
  ```
- **Build:** `./mvnw -B -ntp clean verify`. Two things to watch:
  - If a VS Code Java extension is building the same `target/` concurrently, compilation
    fails with `NoSuchFileException`. Build from a clean `git archive` copy that includes
    `contracts/`.
  - In that copy, pass `-Dc05.identity.jar=<identity-service JAR>`.

## 2. Identity with provisioning

Restart Identity following the `run-local.sh` steps, keeping its DB, and add:

```bash
KAFKA_BOOTSTRAP_SERVERS=localhost:59094 KAFKA_ENABLED=true OUTBOX_ENABLED=true IDENTITY_PROVISIONING_ENABLED=true
IDENTITY_VERIFICATION_URL=http://localhost:5173/verify/result   # BE-008
```

The first start with the outbox enabled applies Identity's platform migration
`200 - create outbox table`. It is additive and keeps existing data.

## 3. Profile against the real Identity

```bash
export SPRING_PROFILES_ACTIVE=local IDENTITY_BASE_URL=http://localhost:8081 IDENTITY_ISSUER=http://localhost:8081 \
  IDENTITY_JWKS_URI=http://localhost:8081/.well-known/jwks.json PLATFORM_SECURITY_JWT_ISSUER_URI=http://localhost:8081
export IDENTITY_CLIENT_SECRET="$(grep -m1 '^IDENTITY_CLIENT_SECRET=' <identity-service>/.local/runtime.env | cut -d= -f2-)"
java -jar profile-service-0.1.0-SNAPSHOT.jar
docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U profile_local -d profile_template < scripts/seed-locations.sql
```

- Take **only** `IDENTITY_CLIENT_SECRET` from Identity's `runtime.env`. Sourcing the whole
  file would point Profile at Identity's `DB_URL` and `APP_PORT`.
- Never run `publish-fixtures`: it publishes fake users.
- The location seed contains one fixture location only ([BE-016]).

## 4. Local edge and Vite

```bash
npm run edge:local                                   # 127.0.0.1:8090, loopback only
VITE_API_URL=http://localhost:8090 npx vite --port 5173 --strictPort --host 127.0.0.1
```

`scripts/local-edge.mjs` routes exact contract paths:

| Paths | Service |
|---|---|
| Public auth paths, `/auth/me`, `/users/me/**`, `/usernames/{u}/availability` | Identity |
| `/profiles/me/**`, `/profiles/{id}/avatar`, `/tutors/{id}`, `/tutors/{id}/certificates/{id}/file`, `/learners/{id}`, `/locations[/{id}]` | Profile |
| `/internal/**`, `/api/v1/admin/**`, `/actuator/**`, `/client-logs/**`, Skill/Marketplace paths, anything else | Denied: 404 `EDGE_ROUTE_NOT_ALLOWED` (a wrong method returns 405) |

The edge also removes `Forwarded` and `X-Forwarded-*` headers, never retries, and logs only
method, path, service, status and duration. Upstreams can be overridden through
`EDGE_IDENTITY_URL` and `EDGE_PROFILE_URL`, but only with loopback URLs. Unit tests:
`tests/local-edge.test.js`.

## Health checks

```bash
curl -s localhost:8081/actuator/health; curl -s localhost:8083/actuator/health
curl -s localhost:5173/api/v1/locations          # through Vite → edge → Profile
```

[BE-015]: ../BACKEND_ISSUES.md#be-015
[BE-016]: ../BACKEND_ISSUES.md#be-016
