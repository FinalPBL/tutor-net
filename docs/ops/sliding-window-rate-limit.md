# Gateway Redis Sliding-Window Rate Limit

## Status

**Implemented/tested for Phase 1; production activation and quotas remain blocked.** `gateway/api-gateway/src/main/resources/sliding-window.lua` implements the atomic Redis TIME/sorted-set window. HTTP and real Redis tests cover concurrency, expiration/TTL, actor isolation, spoofed identity, 429 and bounded outage 503. No live VM3 connection is claimed.

Keys are `rl:v1:<route-id>:<HMAC(issuer/actor)>`, or HMAC of the TCP peer for explicitly public reads. Forwarded identities are stripped. The table below is historical candidate sizing, not enabled defaults. All implemented classes fail closed, including public reads; no fail-open exception exists. Interrupted checks may conservatively consume quota and are not retried.

## Purpose

Phase 1 requires a Redis-backed distributed sliding-window limiter for the stateless gateway. It protects VM2 routes consistently across replicas while Redis runs on VM3 outside K3s.

The existing Profile limiter is insufficient: `DefaultClientLogRateLimiter.java:11-66` is optional, in-memory, per-minute fixed-window state, and `pattern-status-matrix.md:70-74` classifies general rate limiting as a gateway/deployment concern. The gateway uses a separate edge policy.

## Architecture boundary

```text
Client -> VM1 HAProxy/TLS -> VM2 Traefik -> stateless gateway replicas
                                             |-> Redis VM3:6379
                                             |-> allowlisted Service DNS targets
```

Redis is shared infrastructure, not a gateway business database. VM3 endpoint, TLS/auth, private DNS, firewall, and persistence/backup policy remain topology inputs.

## Algorithm

Use an **atomic Redis sliding-window log** per key:

1. Obtain Redis server time (`TIME`) inside the atomic operation.
2. Remove entries older than `now - window`.
3. Count remaining entries.
4. Reject at/above quota and return oldest-entry retry delay.
5. Otherwise add a unique member with expiry no longer than the window and return remaining quota.
6. Execute atomically with Lua or equivalent; application read/modify/write is invalid across replicas.

Bound the operation and expire idle keys. Do not use unbounded lists, keys without TTL, or a local fallback that claims distributed enforcement.

### Key format

```text
rl:v1:{route-class}:{route-id}:{caller-scope}:{subject-scope}
```

Use validated subject for authenticated routes, trusted client ID for machine routes, trusted edge IP only for approved public routes, and bounded `anonymous` fallback. Never derive keys from raw `X-Forwarded-For`, arbitrary headers/body, JWT strings, unvalidated claims, bearer tokens, cookies, or email addresses. Route ID is mandatory.

## Policy classes

Numbers below are starting placeholders, not approved production quotas. Product/operations must confirm them with traffic and SLO evidence.

| Class | Window | Candidate quota | Key | Redis outage |
|---|---:|---:|---|---|
| `public-read` | 60 s | 120 | IP/anonymous + route | Fail open only for approved reads; metric/log |
| `user-read` | 60 s | 120 | Actor + route | Fail closed, dependency-unavailable response |
| `user-mutation` | 60 s | 30 | Actor + route | Fail closed |
| `upload` | 60 s | 10 | Actor + route | Fail closed |
| `admin` | 60 s | 60 | Actor + route | Fail closed |
| `internal` | 60 s | 300 | Client identity + route | Fail closed; alert |
| `stream` | 60 s | 10 connections | Actor/IP + route | Fail closed; established streams unaffected |
| `health` | N/A | Exempt | N/A | Do not mask Redis failure |

New routes default to fail closed. Do not activate candidate values without review.

## Response contract

Allowed requests pass through with `X-RateLimit-Limit`, `X-RateLimit-Remaining`, and `X-RateLimit-Reset`.

Quota rejection returns `429 Too Many Requests`, bounded `Retry-After`, limit/remaining/reset headers, and `application/problem+json` code `TOO_MANY_REQUESTS`. Do not reveal identity, Redis topology, route internals, or key data.

Redis timeout, auth failure, malformed script result, or VM3 unavailability is not quota exhaustion:

- fail-closed classes return bounded RFC 9457 `503 Service Unavailable` and emit dependency-outage telemetry;
- explicitly approved public-read exceptions forward the request and emit high-severity route/outage telemetry;
- never fail open for mutations, uploads, admin, internal, or stream connection attempts;
- never silently use a local limiter while claiming distributed enforcement;
- health/liveness expose only minimum contract detail.

## Redis security and resilience

- Restrict VM3 Redis to approved VM2 sources/ports and private DNS/address.
- Require TLS/authentication when supported; credentials come from approved Secret delivery, never Git.
- Bound connect, command, and pool timeouts.
- Use isolated `rl:v1:` key namespace; bound key/member lengths.
- Prevent limiter eviction from displacing business-critical data; prefer operational isolation.
- Decide whether limiter state is disposable on restart and document backup implications.
- Alert on connection failures, latency, script errors, memory pressure, rejected requests, and fail-open decisions.
- Apply body/header limits before buffering; do not count health as business traffic; perform one consistent check point; do not retry checks in a way that double-consumes quota; do not block event loops during Redis outage.

## Controlled tests

Use controlled stubs/containers, not production dependencies:

1. below-quota allow and exact-boundary reject;
2. oldest entry expiry and idle-key TTL;
3. concurrent enforcement across two gateway instances;
4. Redis server time controls expiry;
5. actor/route keys do not collide;
6. untrusted forwarded identity cannot choose a key;
7. 429 has `Retry-After` and stable ProblemDetail;
8. timeout/auth/script failure follows fail-closed policy;
9. approved public-read fail-open exception works;
10. no local fallback claims distribution;
11. health is not quota-blocked;
12. metrics/logs show decisions;
13. tokens, cookies, passwords, Redis URLs, and raw payloads never appear in logs.

## Observability

Bounded metrics:

- `gateway_rate_limit_allowed_total{route_id,policy_class}`;
- `gateway_rate_limit_rejected_total{route_id,policy_class}`;
- `gateway_rate_limit_dependency_errors_total{route_id,policy_class,error_class}`;
- `gateway_rate_limit_fail_open_total{route_id,policy_class}`;
- `gateway_rate_limit_redis_latency_seconds{operation}`;
- `gateway_rate_limit_script_errors_total{operation}`.

Structured fields: route ID, policy class, decision (`allowed`, `rejected`, `dependency_unavailable`, `fail_open`), HTTP status, trace/correlation IDs, bounded duration, and safe error category.

## Approval checklist

- [ ] VM3 endpoint/firewall/TLS/auth/timeouts/operator recorded.
- [ ] Product owner approves quotas/windows.
- [ ] New routes fail closed until reviewed.
- [ ] Atomic implementation uses Redis server time and TTL.
- [ ] 429/503 headers and RFC 9457 responses tested.
- [ ] Multi-instance/outage tests pass.
- [ ] Metrics/logging bounded and secret-safe.
- [ ] Route registry references class/outage policy.
- [ ] Redis persistence/disposability and backup implications documented.

## Related documents

- [`../adr/0002-spring-cloud-api-gateway.md`](../adr/0002-spring-cloud-api-gateway.md)
- [`service-route-registry.md`](service-route-registry.md)
- [`inventory-vm2.md`](inventory-vm2.md)
- [`safe-cleanup-plan.md`](safe-cleanup-plan.md)
