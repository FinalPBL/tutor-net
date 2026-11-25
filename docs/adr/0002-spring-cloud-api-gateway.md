# ADR 0002: Spring Cloud API Gateway on WebFlux for the VM2 Edge

## Date

2026-11-06

## Status

**Accepted for Phase 1 source implementation; live activation blocked.** The owner authorized implementation and controlled tests on 2026-11-07. Runtime inputs remain mandatory.

## Implementation decision — 2026-11-07

Goal: build the purpose-built reactive Gateway in `gateway/api-gateway/` and VM2-only prepared source. Reuse this implementation as the executable reference; do not maintain a duplicate template application. Delivery base is `932608167b96754024a1c3b2f1e28023a75197eb`, including merged H3/OPS3.

Java 21 / Boot 4.1.1 / Cloud 2025.1.3 are retained. Jackson BOM 3.1.7 reuses the existing service security patch pin; the default 3.1.5 had five fixable HIGH Trivy findings. The [official compatibility table](https://spring.io/projects/spring-cloud/) supports Boot 4.1.x from Cloud 2025.1.2. Clean build and HTTP tests provide implementation evidence.

Explicit Service DNS routes default to disabled. JWT pins RS256 with issuer/audience/subject/expiry checks and bounded JWKS retrieval; scopes/relay are per route. Redis TLS/ACL and a shared high-entropy HMAC key are required. The Lua sorted-set window uses Redis TIME and TTL. All Redis failures return 503, all quota rejections return 429/Retry-After; there is no fail-open exception.

Forwarded headers are stripped and never trusted; anonymous routes use conservative TCP-peer quotas until proxy-chain approval. No retries or circuit breaker is enabled without route-specific evidence. Finite connection pool, deadlines, header/body limits apply. Streams are rejected until a dedicated connection/lifetime contract exists. External baggage and OTLP export remain disabled until approved; W3C trace state is validated; bounded request/correlation IDs and W3C parent propagation are implemented.

New Gateway/Operator Applications are outside active root composition, manual-sync, without prune/finalizers. The Gateway has zero replicas and no release image, active public Ingress or unverified external egress. H3's VM2 local-path telemetry PVCs and Argo control-plane Redis are preserved under the latest owner instructions, superseding the original prompt's stricter telemetry placement statement.

See [implementation](../../gateway/api-gateway/README.md), [verification](../ops/phase1-verification.md) and [Phase 2 runbook](../ops/phase2-runbook.md). The remaining original audit discussion describes the `30ff63d` checkpoint; statements about implementation being unavailable are historical. Unknown production values block activation, not isolated Phase 1 tests.

## Context

TutorNET Phase 1 needs a stateless application gateway on VM2, behind the VM1 HAProxy/TLS edge and VM2 Traefik, and in front of allowlisted Kubernetes Services. The gateway must provide routing, edge authentication, CORS and security headers, distributed rate limiting, trace/correlation propagation, bounded proxy resilience, WebSocket/SSE/upload handling, probes, and structured logs.

The repository has no deployable `gateway/api-gateway/` implementation. `gateway/README.md` marks it not implemented, and workspace rules prohibit cloning the business-service template or placing business persistence in a gateway. The current repository baseline is a single-VM/single-node K3s design, while the Phase 1 owner topology is three VMs: VM1 edge, VM2 application/K3s, and VM3 stateful services. This ADR records the target boundary; it does not claim that the target topology is live.

## Evidence and baseline

The design is grounded in repository evidence rather than live-cluster assertions:

- Branch: `task/ops-vm2-k3s-gateway`.
- Baseline HEAD supplied for this audit: `30ff63d312cf294e9273abd2da4b2234ea1a49fc`.
- `gateway/README.md` says the deployable gateway is not implemented.
- `templates/spring-api-gateway-template/README.md` is planned and purpose-built; the backend template is not a gateway template.
- `services/profile-service/pom.xml` pins Java 21, Spring Boot 4.1.1, and Spring Cloud BOM 2025.1.3, but that does not itself prove the selected gateway artifact is compatible.
- Current HAProxy configuration is TCP pass-through to Traefik NodePorts `30080` and `30443`; current Traefik values enable HTTPS redirect, a Let's Encrypt resolver, persistent ACME storage, JSON access logs, and Prometheus metrics.
- Current Kubernetes documentation describes a single-node cluster and an in-cluster `tutornet-infra` convention, but `infrastructure/kubernetes/cluster/namespaces/` has no `tutornet-infra.yaml`; the root Kustomize composition omits Profile, gateway, frontend, and stateful workload composition.
- Current Argo root tracks `dev`, uses the `default` project, and enables automated `prune: true` and `selfHeal: true`.
- Profile Service is MVC, not a reactive gateway. Its documented compatibility ceiling is 10 MB per file, 11 MB per request, 12 MB Tomcat swallow, and 32 KB request headers; its request context uses `X-Request-Id` and `X-Correlation-Id`.
- Production Identity issuer, JWKS, audience, algorithms, scopes/roles, and service-credential values are not approved repository facts.

## Decision

### 1. Purpose-built reactive runtime and compatibility

Use **Spring Cloud Gateway Server WebFlux** as a separate purpose-built gateway template, later instantiated as `gateway/api-gateway/`. It is a reactive routing and edge-policy component, not a business microservice.

The compatibility baseline is **Java 21, Spring Boot 4.1.1, and Spring Cloud BOM 2025.1.3**. Compatibility is a required build gate: the exact Spring Cloud Gateway artifact and dependency graph must be checked against the official compatibility matrix and a clean Maven build before implementation is accepted. The Profile Service POM is evidence of repository pins, not proof of gateway compatibility.

The gateway must not copy `spring-backend-microservice-template/` and must not contain JPA, Flyway, business entities, business repositories, business migrations, Kafka event handling, or a service-owned database. Redis is an external edge-limiter dependency only; it is not gateway business storage.

### 2. Hop ownership: VM1, Traefik, and gateway

The intended flow is:

```text
Client -> VM1 HAProxy/TLS edge -> VM2 Traefik -> Gateway Service -> allowlisted Kubernetes Service DNS
```

- **VM1 HAProxy/TLS edge owns:** the public edge connection, the final accepted TLS/forwarding mode, external connection policy, and the trusted-proxy source boundary. The production TLS termination choice is **BLOCKED** because the current HAProxy file is TCP pass-through and current docs assign TLS to Traefik.
- **VM2 Traefik owns:** Kubernetes ingress admission, entry-point redirect behavior, certificate handling if the accepted transition leaves TLS at Traefik, and ingress-to-gateway delivery. Traefik is not the application authorization or rate-limit owner.
- **Gateway owns:** static application route selection, JWT resource-server validation, route policy, CORS/security headers, Redis sliding-window enforcement, request/response context, application resilience, and safe edge error mapping.

Before activation, the owner must record exactly one VM1-to-VM2 contract: VM1 termination and HTTP forwarding, VM1 termination with re-encryption, or TCP pass-through with Traefik termination. That record must identify certificate storage/renewal, redirect ownership, trusted proxy ranges, forwarded-header behavior, client-IP derivation, and WebSocket upgrade handling. Raw external `X-Forwarded-For` is never caller identity.

### 3. Explicit Kubernetes Service DNS routes; no discovery locator

Gateway routes are a reviewed, static allowlist in [`../ops/service-route-registry.md`](../ops/service-route-registry.md). A client cannot supply a target URI, host, scheme, namespace, service, or port. Each enabled route names one approved Kubernetes Service DNS target and preserves the approved external `/api/v1/...` path unless its contract explicitly says otherwise.

Use Kubernetes Service DNS, for example the provisional Profile target `profile-service.tutornet-staging.svc.cluster.local:8080`, only after the Service, namespace, NetworkPolicy, workload, and Argo composition are rendered and reviewed. Do not use Eureka, Consul, a discovery locator, ClusterIP literals, node IPs, localhost, or arbitrary private targets. Identity and frontend routes remain disabled until their contracts and deployable artifacts exist.

### 4. JWT resource-server contract

The gateway is an OAuth2 **resource server only**. It validates bearer tokens before protected forwarding and does not issue tokens or act as an Identity service. Token relay is disabled by default; forwarding a user token requires a separately approved downstream contract.

The production contract must specify all of the following before protected routes are enabled:

- issuer URI and/or explicit JWKS URI;
- trusted JWKS retrieval and key-rotation behavior;
- allowed signature algorithms, with no algorithm chosen from an untrusted token header;
- audience and required scopes/roles per route class;
- clock-skew policy, token lifetime handling, and issuer/audience failure behavior;
- JWKS outage/cache behavior and bounded timeouts;
- RFC 9457-safe 401/403 responses without token or topology disclosure.

Production values are **UNKNOWN/BLOCKED**. Local Profile proposals are not a production Identity contract. Machine-to-machine service identity and delegated user identity are distinct contracts.

### 5. Forwarded headers, TLS, CORS, and security headers

Only a configured, authenticated proxy chain may supply trusted forwarded headers. The gateway must strip or overwrite untrusted `Forwarded`, `X-Forwarded-*`, host-related, and client-identity headers before using them. It must derive client IP only from the accepted VM1/Traefik chain and never from a caller-controlled header.

The gateway applies an explicit CORS policy per route class. Origins, methods, headers, credentials, preflight caching, and exposed response headers are allowlisted; wildcard origins are not combined with credentials. It emits baseline security headers appropriate to a proxy boundary (for example content-type sniffing protection, framing policy, referrer policy, and an approved content-security policy where applicable) without overwriting service semantics accidentally. TLS policy, certificates, HSTS scope, and redirect ownership remain **BLOCKED/UNKNOWN** until the VM1/Traefik owner approves them.

### 6. W3C and TutorNET request context

Propagate W3C `traceparent` and valid `tracestate`; reject, regenerate, or sanitize malformed or overlong context. Baggage is not accepted or propagated without an explicit bounded policy. The gateway creates an edge span when needed and propagates context downstream.

Generate or validate bounded `X-Request-Id` and `X-Correlation-Id` using the repository-safe character policy. Return them on responses and propagate them downstream. Emit structured JSON access/error events containing route ID, method, status, duration, trace ID, request ID, and correlation ID. Never log Authorization headers, cookies, client secrets, raw JWTs, Redis credentials/URLs, or sensitive bodies.

### 7. Custom VM3 Redis Lua sorted-set sliding window

Use the custom algorithm defined in [`../ops/sliding-window-rate-limit.md`](../ops/sliding-window-rate-limit.md): an atomic Redis Lua **sorted-set sliding-window log**, explicitly **not** a stock token bucket. The script obtains Redis server `TIME`, removes expired scores, counts remaining members, rejects at quota, or inserts a unique member and applies a bounded TTL. Keys use HMAC-derived, bounded caller material and route identity; bearer tokens, cookies, email addresses, and raw untrusted headers never become keys.

The Redis connection is to VM3 outside K3s and remains **BLOCKED** until its private endpoint/DNS, firewall, TLS/authentication, credentials delivery, timeout, persistence/disposability, and owner are approved. Atomicity must hold across gateway replicas; application read/modify/write and local fallback counters are prohibited.

Quota rejection returns `429 Too Many Requests` with `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining: 0`, and `X-RateLimit-Reset` plus safe RFC 9457 Problem Details. Redis outage is different from quota exhaustion: authenticated/user mutations, uploads, admin, internal, and stream connection attempts fail closed with bounded `503`; only an explicitly approved public-read exception may fail open. Health probes are not quota traffic.

### 8. Resilience and request limits

Use per-route-class bounded connect, response, and overall timeouts; circuit breakers for unstable dependencies; and bulkheads for expensive or long-lived traffic. Retry only safe, idempotent operations after an explicit policy review. Do not automatically retry mutations, uploads, WebSocket upgrades, SSE, or a request after an uncertain downstream write.

Enforce header, body, upload, stream, connection, and WebSocket message limits before unbounded buffering. Gateway limits must not exceed downstream limits. Profile currently documents 10 MB file, 11 MB request, 12 MB swallow, and 32 KB headers; those are compatibility ceilings, not a universal production quota. SSE and WebSocket connections need bounded connection counts, idle/maximum lifetime policy, backpressure, and shutdown/drain behavior. Upload routes are authenticated, rate limited, and never automatically retried.

### 9. Probes, observability, image and release ownership

Provide startup, readiness, and liveness probes with minimal public detail. Readiness may verify required gateway configuration and a bounded Redis dependency according to the approved outage design; one downstream business-service outage must not make the whole gateway unready. Expose no public actuator administration or debug route.

Use structured JSON logs, bounded-label metrics, OpenTelemetry trace propagation/export, graceful termination, non-root execution, dropped capabilities, read-only root filesystem where supported, bounded temporary storage, explicit resources, and secret references. The image must be identified by immutable digest or commit SHA; release/image publication belongs to the CI/release owner, and Argo owns desired-state reconciliation. No image tag or deployment is live by this ADR.

### 10. Rollback and Phase 2 gates

Rollback is a stateless route/image/configuration rollback: disable the affected registry entry, drain traffic, restore the last known-good immutable gateway image/configuration through reviewed GitOps, and retain logs/metrics/traces. Do not roll back by deleting VM3 data, Redis state, Kubernetes PV/PVC/StatefulSet objects, ACME state, backups, or credentials. Current Argo `prune: true` means removal from desired state can delete resources; cleanup requires the interlock in [`../ops/safe-cleanup-plan.md`](../ops/safe-cleanup-plan.md).

Phase 2 is gated on Phase 1 evidence: approved VM1/VM2/VM3 topology and ownership; Identity issuer/JWKS/audience/algorithm/scopes contract; route registry review; VM3 Redis and firewall evidence; compatibility build; rendered-manifest/security checks; controlled HTTP/WebSocket/SSE/upload tests; multi-instance Redis/outage tests; redacted observability; image digest/release evidence; and a rehearsed no-delete rollback. New services, routes, public frontend exposure, token relay, advanced retries, and any service discovery mechanism require their own contract/review; they are not inferred from Phase 1.

## Rejected alternatives

- **Spring MVC/RestClient gateway:** rejected because it makes streaming and upgrade semantics a custom blocking design.
- **Custom WebFlux proxy:** rejected because it recreates route matching, proxy filters, security integration, header hygiene, and failure semantics already supplied by Spring Cloud Gateway.
- **Traefik-only application gateway:** rejected as the sole policy layer because Traefik does not replace application JWT validation, the custom Redis sliding window, route-class resilience, or application trace/correlation policy.
- **Eureka, Consul, Config Server, or a discovery locator:** rejected because static Kubernetes Service DNS is sufficient and makes the allowlist auditable.
- **Stock token bucket:** rejected because Phase 1 requires an exact sliding-window policy with Redis server time, sorted-set expiry, and explicit retry semantics.

## Consequences

The gateway remains stateless, independently replaceable, and aligned with Kubernetes DNS. WebFlux supports ordinary HTTP plus WebSocket/SSE forwarding without business aggregation. Static routes, bounded proxy policy, W3C context, and Redis atomicity improve consistency across replicas.

The costs are a separate reactive build/test surface, VM3 Redis and network dependencies, unresolved TLS ownership, incomplete Identity/frontend contracts, and operational care around Argo pruning. Those costs are accepted for design, not evidence of live activation.

## Activation gates

- [ ] Branch and baseline revision are recorded for the implementation change.
- [ ] Java 21 / Boot 4.1.1 / Cloud BOM 2025.1.3 gateway compatibility passes a clean build.
- [ ] VM1/VM2/VM3 addresses, DNS, firewall, TLS owner, and forwarded-header chain are approved.
- [ ] VM3 Redis endpoint, TLS/authentication, HMAC secret delivery, timeout, persistence/disposability, and owner are approved.
- [ ] Production Identity issuer/JWKS/audience/algorithms/scopes/roles/key rotation are approved.
- [ ] Route registry has only reviewed, allowlisted Service DNS routes; unknown Identity/frontend routes remain disabled.
- [ ] Sorted-set Lua limiter passes boundary, TTL/cardinality, concurrency, outage, and multi-instance tests.
- [ ] CORS, security headers, W3C propagation, uploads, WebSocket/SSE, timeouts, retries, circuit breakers, and probes are tested.
- [ ] Rendered manifests, NetworkPolicies, RBAC, image digest/SBOM/security checks, and log redaction pass.
- [ ] Argo project/scope and prune interlock prevent accidental stateful deletion; safe cleanup and rollback rehearsal pass.

## Related records

- [`0001-profile-template-conversion.md`](0001-profile-template-conversion.md)
- [`../ops/inventory-vm2.md`](../ops/inventory-vm2.md)
- [`../ops/service-route-registry.md`](../ops/service-route-registry.md)
- [`../ops/sliding-window-rate-limit.md`](../ops/sliding-window-rate-limit.md)
- [`../ops/safe-cleanup-plan.md`](../ops/safe-cleanup-plan.md)
