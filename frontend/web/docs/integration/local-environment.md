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

## 3b. Marketplace (:8084) and Skill (:8085) — Phase 2A/2B

Neither service has a local runbook yet ([BE-026]). Phase 2B ran both from `git archive HEAD`
builds (`mvnw -o -DskipTests package`), each with its own `postgres:18-alpine` container:

| Service | Database | Key environment |
|---|---|---|
| Skill | `127.0.0.1:55437` `skill_db` | `SPRING_PROFILES_ACTIVE=local SECURITY_MODE=JWT APP_PORT=8085`, Identity issuer/JWKS, `GRPC_SERVER_ENABLED=true GRPC_SERVER_PORT=59090` + `GRPC_TLS_*` |
| Marketplace | `127.0.0.1:55436` `marketplace_db` | `SPRING_PROFILES_ACTIVE=local SECURITY_MODE=JWT APP_PORT=8084`, Identity issuer/JWKS, `KAFKA_BOOTSTRAP_SERVERS=localhost:59094 KAFKA_ENABLED=true`, `SKILL_GRPC_ENABLED=true SKILL_GRPC_TARGET=localhost:59090 SKILL_GRPC_AUTHORITY=localhost` + `SKILL_GRPC_*` certificates |

- Skill validation runs for real (no no-op validator): the gRPC link needs mTLS. A throwaway
  local CA, a server certificate (`DNS:localhost`) and a client certificate with
  `URI:spiffe://tutornet/marketplace-service` were generated with `openssl` outside the
  repository (PKCS#8 keys, 7-day validity). Never commit them.
- The Skill catalog starts empty. Subjects and grades were created through the Skill ADMIN API
  (`POST /api/v1/subjects`, `/api/v1/grades`, ADMIN JWT); Skill generates the UUIDs. The local
  ADMIN comes from `services/identity-service/scripts/bootstrap-admin.sql` (one-time).
- TUTOR is granted by that ADMIN through `PUT /api/v1/admin/users/{id}/roles/TUTOR` ([BE-012]).

## 3c. Restarting after a reboot (verified 2026-11-30)

- The local containers (`tutornet-identity-local-*`, `tutornet-profile-template-local-*`,
  `tutornet-profile-local-s3`, `tutornet-marketplace-local-postgres`,
  `tutornet-skill-local-postgres`) have restart policy `no`: after Docker stops they stay
  `Exited` until `docker start <name>`. Data survives in their volumes.
- **Mailpit:** the Selenium preflight fails with `mailpit.ok=false` when
  `tutornet-identity-local-mailpit-1` is stopped (the 2026-11-29 04:17Z run started 29 s before
  the container came back). Check `curl -s localhost:58025/api/v1/info` before `npm run test:e2e`.
- **Builds:** build every service from a `git archive HEAD` copy outside the repository. The
  prebuilt `services/identity-service/target` jar can be older than HEAD.
- **Identity (HEAD):** start with `SPRING_PROFILES_ACTIVE=local` ([BE-022]); `local,local-docs`
  is rejected (`PERMIT_ALL` check).
- **Profile (HEAD) does not start** ([BE-021]); run a `332b60d^` build, which differs from HEAD
  only by the missing `@Autowired`.
- gRPC certificate properties are plain file paths (`Path.of`), not `file:` URLs.
- **Mailpit SMTP hangs through the Docker port (observed 2026-11-30 after heavy swapping):**
  Mailpit looks up the client's reverse DNS before its greeting, and Docker Desktop's embedded DNS
  stopped answering PTR queries for the forwarded gateway address, so the greeting took longer than
  Identity's 5 s SMTP timeout and no verification email was sent (a Docker restart did not help).
  Local workaround, nothing committed: a relay on the same network,
  `docker run -d --name tutornet-local-smtp-relay --network tutornet-identity-local_default -p 127.0.0.1:51026:1025 alpine/socat TCP-LISTEN:1025,fork,reuseaddr TCP:tutornet-identity-local-mailpit-1:1025`,
  and Identity started with `SMTP_PORT=51026`. On an 8 GB machine, close other JVMs before Selenium.
- Start Skill before Marketplace. The first `POST /opportunities` after starting both together
  once answered `503 DEPENDENCY_UNAVAILABLE` after 10.4 s; it was not reproduced after
  restarting either service alone (see marketplace-service.md).

## 3d. Lightweight local mode for an 8 GB Mac (2026-12-01)

Observed before: swap 11.7 GB, Kafka 1.1 GB RAM / 165 % CPU (image default `-Xms1G -Xmx1G`),
five Spring Boot JVMs at 320–384 MB heap each, and three Java language servers in VS Code.
Nothing below changes backend source, compose files or production configuration.

**Launcher (local only, outside the repository):** `~/.tutornet-local/dev-stack.sh`, with the
built jars in `~/.tutornet-local/jars` (survive a reboot; rebuild only when backend code changes,
from a `git archive` copy as in §3c).

| Command | Starts | Use for |
|---|---|---|
| `dev-stack.sh core` | Identity, Skill, Profile, Marketplace, their databases, S3, Mailpit, edge, Vite — **no Kafka** | My Requests, Find Requests, offers, My Learning / My Teaching, profiles, admin |
| `dev-stack.sh social` | core + Social Content | Home feed, posts, comments |
| `dev-stack.sh events` | core with Kafka (low heap) | registering **new** accounts (Identity → Profile provisioning) |
| `dev-stack.sh status` / `stop` | — | memory per service; graceful stop (containers stopped, never removed) |

Runtime status: only `core` has been started and checked (2026-12-02). **`social` and `events` have
not been verified at runtime** (script syntax and the Kafka compose merge only).

- Services start one at a time (each waits for `/actuator/health`), Skill before Marketplace.
- Without Kafka every service runs with `KAFKA_ENABLED=false` (environment only). The outbox stays
  **on** for Profile, Skill, Marketplace and Social Content: their writes require it — Marketplace
  does not start without `OutboxService`, and with `OUTBOX_ENABLED=false` every Profile photo change
  failed with 500 (`ConfigurationException: Profile event publication is required but disabled`).
  Identity keeps its default (outbox off) unless `events`. Events are written to the outbox tables
  while Kafka is off; whether they are kept and published once Kafka runs again has **not been
  verified**. Verified after a reboot: `core` up, JVMs ≈ 210–250 MB RSS each (≈ 0.9 GB total),
  containers ≈ 0.38 GB; photo upload works. Existing accounts and all Marketplace flows work; a newly registered account gets no
  Profile until it is provisioned with `events`. Notification is blocked anyway (BE-027).
- JVM per service: `-Xmx` 256 MB (Identity, Profile), 224 MB (Marketplace), 192 MB (Skill, Social)
  with `-Xms64m -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=64m -Xss512k
  -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError`; database pools 3.
- Kafka (`events` only): `~/.tutornet-local/kafka-lowmem.override.yaml` is layered on
  `services/profile-service/compose.yaml` (`KAFKA_HEAP_OPTS=-Xms128m -Xmx384m`, 1 CPU, 768 MB
  limit). Compose recreates the Kafka container; its volumes are kept.

**Footprint:** `core` ≈ 1.5 GB measured (4 JVMs ≈ 0.9 GB, containers ≈ 0.38 GB, Vite + edge
≈ 0.25 GB) instead of ≈ 5 GB; `events` adds ≈ 0.5 GB.

**Docker Desktop (Settings → Resources):** Memory 2.5 GB for `core`/`social` (3 GB with `events`),
CPUs 4, Swap 512 MB; enable Resource Saver; keep Kubernetes off.

**VS Code:** three Java language servers ran at once (Red Hat Java `-Xmx2G`, Oracle Java
`-Xmx1G`, Gradle server). For frontend work disable *Language Support for Java (Oracle)* and
*Gradle for Java* in this workspace (the services use Maven), and set
`"java.server.launchMode": "LightWeight"` or `"java.jdt.ls.vmargs": "-Xmx768m"`.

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
| `/opportunities` (GET, POST), `/opportunities/mine`, `/opportunities/{id}` (GET, PUT), `/opportunities/{id}/cancel`, `/opportunities/{id}/offers` (GET, POST), `/offers/mine`, `/offers/{id}/accept`, `/offers/{id}/reject`, `/learning-relationships/mine` | Marketplace (same set as the Gateway, `workload.yaml` lines 109–119) |
| `GET /subjects[/{id}]`, `GET /grades[/{id}]`, `GET /skills[/{uuid}]`, `GET /tutors/{id}/capabilit(y\|ies)`, `PUT /tutors/{id}/(teaching-pairs\|skills)` | Skill (catalog reads and tutor capability; ADMIN writes and skill relationships are not exposed) |
| Admin (since 2026-12-01): the Gateway admin routes of Identity, Profile, Skill writes and Social Content moderation — see [admin-dashboard.md](admin-dashboard.md) | Identity / Profile / Skill / Social |
| `/internal/**`, `/actuator/**`, `/client-logs/**`, other `/api/v1/admin/**` paths, anything else | Denied: 404 `EDGE_ROUTE_NOT_ALLOWED` (a wrong method returns 405) |

The edge also removes `Forwarded` and `X-Forwarded-*` headers, never retries, and logs only
method, path, service, status and duration. Upstreams can be overridden through
`EDGE_IDENTITY_URL`, `EDGE_PROFILE_URL`, `EDGE_MARKETPLACE_URL` and `EDGE_SKILL_URL`, but only
with loopback URLs. Unit tests:
`tests/local-edge.test.js`.

## Health checks

```bash
curl -s localhost:8081/actuator/health; curl -s localhost:8083/actuator/health
curl -s localhost:8084/actuator/health; curl -s localhost:8085/actuator/health
curl -s localhost:5173/api/v1/locations          # through Vite → edge → Profile
```

[BE-012]: ../BACKEND_ISSUES.md#be-012
[BE-015]: ../BACKEND_ISSUES.md#be-015
[BE-026]: ../BACKEND_ISSUES.md#be-026
[BE-016]: ../BACKEND_ISSUES.md#be-016
[BE-021]: ../BACKEND_ISSUES.md#be-021
[BE-022]: ../BACKEND_ISSUES.md#be-022
