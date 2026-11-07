# TutorNET API Gateway

Purpose-built Spring Cloud Gateway Server WebFlux; Java 21, Boot 4.1.1 and Cloud
2025.1.3, with the repository's Jackson 3.1.7 security patch pin. No business persistence, registry server, token issuance or optional
business capability. [ADR](../../docs/adr/0002-spring-cloud-api-gateway.md).

Run `mvn -U -B -ntp clean verify` using Maven 3.9+ and Java 21. Docker is required
for the real Redis fixture; unavailable Docker is a test failure, never a skip.
The tests start local JWKS/backend fixtures, generate ephemeral RSA keys, and
exercise HTTP and Redis. No real Identity/VM3 connection is used.

The default starts with no routes and denies all application traffic. Only
`/actuator/health/liveness` and `/actuator/health/readiness` are unauthenticated;
Ingress must never expose actuator. Readiness tracks process readiness, not all
backends; Redis failure causes request-level 503 and does not restart the fleet.

## Configuration contract

Configuration is supplied through a mounted application YAML and Secret refs.
Never put secrets into target URIs or Git. Enabling routes requires:

- `gateway.issuer`, `jwks` (HTTPS), `audience`, and `key-secret` (minimum 32 bytes;
  random high-entropy value, identical across replicas, delivered as a Secret).
- `spring.data.redis.host`, `port`, `username`, `password`, `ssl.enabled=true`:
  authenticated VM3 TLS endpoint and JVM-trusted CA. Do not use Argo Redis.
- `gateway.origins`: exact approved HTTPS origins. No wildcard or credentialed
  cookies; bearer authorization only, no session persistence or login.
- `gateway.routes`: reviewed entries with `id`, `path`, `methods`, `target`,
  `limit`, `window-ms`; optional `scope`, `public-route` and `relay-token`.
  Defaults are protected, no relay, no routes. Add required scopes explicitly.
  Numeric quotas require owner approval; no production quota is inferred here.

Targets must be HTTP(S) Service DNS in `tutornet-staging` on 8080, without query,
userinfo, fragment or path. Paths are preserved. No discovery locator, wildcard
catch-all, Identity/internal/admin default route, or client-controlled target.
Startup rejects overlapping literal/parameterized route paths and methods. Route review owns least-privilege scopes.
The `local-test` profile permits loopback HTTP fixtures; deployment preflight
must reject that profile. It is never a deployed runtime profile.

JWT validation pins RS256 and enforces signature, issuer, audience, subject and
expiry, with Spring's default timestamp skew and bounded JWKS connect/response
timeouts (1s/2s). JWKS caching/rotation follows Nimbus; require Phase 2 rotation
and outage evidence before activating Identity. Tokens are stripped unless a
route explicitly approves relay. Services retain their own authorization.

All inbound Forwarded/X-Forwarded headers, client identity headers, baggage and raw
tracestate are removed; the W3C propagator regenerates validated trace state. The gateway trusts no forwarded client IP yet; anonymous
routes share a conservative TCP-peer quota behind Traefik. Do not enable per-IP
public quotas until the proxy chain is approved. No forwarded headers are
regenerated. W3C traceparent and bounded request/correlation IDs propagate;
invalid IDs are replaced. JSON request logs exclude URL queries/bodies/tokens.

The Lua sorted-set limiter uses Redis TIME and one atomic script, unique members,
TTL and route + HMAC(issuer/actor) keys shared across replicas. Replayed/refreshed
tokens for one actor share quota. Allowed responses expose remaining/reset;
429 includes Retry-After; all Redis errors/timeouts fail closed with distinct
503 Problem Details. No local fallback or implicit fail-open. Window is
`(now-window, now]`; state is disposable with a documented reset on Redis loss.
Memory is O(active actor-route keys × quota), capped at 10,000 entries per key;
TTL bounds idle keys, not total attacker-driven cardinality. VM3 must approve
operational isolation, capacity/eviction and alerting before public routes.

Connect/response deadlines are 1s/5s with a 200-connection pool and 1s acquire
deadline. No retries avoid duplicate mutations/uploads. A circuit breaker is
not enabled without route-specific evidence; Redis already has bounded 503.
Bodies are bounded to 11MiB even without Content-Length; headers to 32KB.
WebSocket/SSE upgrades are explicitly disabled until a registered streaming
route supplies connection/lifetime/backpressure limits. Ordinary HTTP and
multipart uploads use streaming forwarding, without retry or body aggregation.

OTel propagation and JSON logging are enabled; exporting metrics/traces is
disabled until H3 approves transport, collector ingress and exact endpoint.
Configure `management.opentelemetry.tracing.export.otlp.endpoint` and
`management.tracing.export.enabled` only with that approval. Keep payload/URL
details and HTTP wire logging disabled. Limiter counters have route/decision
labels only. Never label telemetry by actor, token, IP or request ID.

Build a local image with `docker build -t tutor-net/api-gateway:phase1 .` after
verification. Publish and record the scanned image digest before Phase 2. Base
image digests and SBOM/scan evidence are release gates; tags are not deployment
identities. [Prepared manifests](../../infrastructure/kubernetes/ops2/README.md)
remain outside the active root and at zero replicas.
