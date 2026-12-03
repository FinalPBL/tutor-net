# H1/H2/H3 observability contract

**Status:** H3 DESIRED STATE — LOCALLY VALIDATED / NOT DEPLOYED. Runtime
acceptance is blocked.

**Owner:** H3 documentation and observability desired-state boundary.

This report adapts the Phase 3 external observability report to the current
worktree. It records H3 desired state, local chart/configuration validation,
and target handoffs. It does not change production code, frontend, services,
gateway, contracts, CI/security, deployment, Git, or another worktree. No IP
address, API CIDR, origin value, credential, token, or secret is recorded here.

## 1. Evidence boundary

This contract separates H1 backend logging, H2 browser behavior, and H3
observability infrastructure. Local validation covers the pinned chart renders
and static manifests only; it is not evidence of deployment or runtime behavior.

## Status vocabulary

Every requirement in this contract uses one of these explicit H3 statuses:

- **VERIFIED:** directly evidenced in committed source, tests, or static
  configuration. It is not proof of a rendered chart, deployed workload, or live
  cluster.
- **PROPOSED:** desired-state or target behavior recorded for review, pending
  chart schema/render validation, owner approval, or deployment evidence.
- **BLOCKED:** not evidenced or dependent on an external implementation, decision,
  approval, tool, or runtime environment that is not available in this worktree.

`UNKNOWN / PENDING` remains explanatory language inside evidence notes; it must not
be silently converted into a configured value. `Committed evidence`, `Target
contract`, and `Blocked runtime` in older checkpoint text map to the three labels
above.

## H1/H2/H3 requirement status matrix

| Requirement | Status | Evidence / dependency boundary |
|---|---|---|
| Browser tracing protocol and span lifecycle | PROPOSED | Browser must create sampled operation/network spans, finish exactly once on response/error/abort/timeout, and export independently. No browser implementation is present in reviewed H1/H2 worktrees. |
| Approved OTLP transport | BLOCKED | OTLP/HTTP is declared in the Collector/Tempo desired state, but the approved browser transport and reachable endpoint are UNKNOWN / PENDING. Direct browser-to-Tempo is not approved. |
| Receiver/proxy architecture | BLOCKED | Collector OTLP/HTTP receiver is static configuration; H1/Gateway-approved telemetry receiver/proxy and trust boundary are not evidenced. |
| H2/browser configuration keys | PROPOSED | Existing server keys include `management.tracing.sampling.probability`, client-log bounds, CORS keys, and security keys. No committed browser exporter/proxy key exists; H2 must define approved names. |
| Origin and CORS policy | BLOCKED | Origins are configuration-driven through `platform.security.cors-allowed-origins`; committed CORS headers omit `traceparent` and `tracestate`. No deployed origin is authorized here. |
| W3C `traceparent` / `tracestate` propagation | BLOCKED | Current evidence proves custom request/correlation IDs and current-span observation only. Browser→Gateway→backend extraction/forwarding and W3C CORS support require H1/H2/Gateway changes and tests. |
| Browser→Gateway→Backend correlation | BLOCKED | No reviewed browser or Gateway implementation proves propagation. `requestId`/`correlationId` must remain distinct from W3C trace/span IDs. |
| Client-log authentication and rate limiting | VERIFIED | Client-log endpoint inherits platform auth, actor/IP limits, body/batch bounds, and async ingestion. This does not authorize anonymous browser OTLP. |
| Browser OTLP authentication and rate limiting | BLOCKED | Browser OTLP auth, trust boundary, and distributed edge quota are not approved or evidenced. |
| Sampling, batching, retry, and timeout behavior | PROPOSED | Server sampling and Collector batch/exporter retry are committed/static. Browser sampling, queue, retry, flush, and timeout policy is not implemented or approved. |
| Sensitive-data redaction | BLOCKED | `LogSanitizer` proves key masking, control-character removal, and bounds; a complete allowlist and universal PII guarantee remain unproven. H1/H2 must enforce allowlisted technical attributes. |
| Trace/span ID conventions | PROPOSED | Target is W3C 32-lowercase-hex trace IDs and 16-lowercase-hex span IDs; `requestId` and `correlationId` are separate bounded application IDs. Runtime validation is absent. |
| Loki/Tempo correlation | PROPOSED | Grafana values declare Loki derived `traceId` → Tempo and Tempo `tracesToLogs`; Loki label mapping, rendered datasource behavior, and navigation are unverified. |
| Failure isolation | PROPOSED | Separate Collector logs/traces pipelines, bounded processors, exporter retries, and async client logs are static evidence. Runtime loss/backpressure/circuit-breaker behavior is not proven. |
| H1/Backend dependencies | BLOCKED | H1/Gateway receiver, browser instrumentation, and Profile/Backend OTLP producer are not evidenced; Profile deployment itself remains incomplete. |
| H2 implementation requirements | PROPOSED | H2 must preserve PlatformLogEvent/PlatformEventLogger semantics, `FRONTEND` + `CLIENT` client logs, authentication, bounds, redaction, CORS decision, and tests; client-log ingestion must not create spans. |
| Runtime acceptance tests | BLOCKED | Required browser, Gateway, backend, Loki, Tempo, Grafana, policy, failure-isolation, and retention tests are documented in this contract but no live cluster or approved receiver is available. |

## 2. H1 backend platform logging contract

### 2.1 Event envelope and structured logging

| Component | Exact source path | Contract evidence |
|---|---|---|
| `PlatformLogEvent` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/PlatformLogEvent.java` | Event envelope containing timestamp, receipt time, `LogSource`, level, `LogEventType`, action, message, request/correlation IDs, optional trace/span IDs, actor, execution location, duration, error/exception fields, and bounded metadata. It is a data carrier; it does not create spans or send telemetry. |
| `PlatformEventLogger` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/PlatformEventLogger.java` | H1-owned Spring component using the `platform.events` SLF4J logger. It emits backend structured key/value fields; accepted H2 ClientLog events are sanitized and ingested by the backend before being logged. |
| `LogSource` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/LogSource.java` | Values are `BACKEND` and `FRONTEND`; `FRONTEND` means an accepted browser-originated log at the backend endpoint, not a direct browser write to Loki and not a span. |
| `LogEventType` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/LogEventType.java` | Includes `HTTP`, `APPLICATION`, `BUSINESS`, `AUDIT`, `SECURITY`, `INTEGRATION`, `SCHEDULER`, and `CLIENT`; client ingestion uses `CLIENT`. |
| `LogSanitizer` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/logging/LogSanitizer.java` | Removes control characters, bounds text/metadata/nesting, returns immutable sanitized structures, and masks sensitive key/header names. Current evidence is not a complete PII detector or formal allowlist. |

Structured console/file intent is configured by the `logging.structured.*`,
`logging.file.name`, and `logging.logback.rollingpolicy.*` keys in
`spring-backend-microservice-template/src/main/resources/application.yml` and
the corresponding Profile Service application YAML. Those settings do not
prove collection, Loki availability, or Grafana lookup.

A client event may copy an existing context `traceId`/`spanId`; those fields are
correlation references only. `ClientLogIngestionService` does not call a tracer,
start a span, or send OTLP. **No client-log span is created.**

### 2.2 Client-log request and ingestion contract

| Component | Exact source path | Contract evidence |
|---|---|---|
| `ClientLogEntryRequest` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/ClientLogEntryRequest.java` | Accepts timestamp, non-blank level (bounded), non-blank message (bounded), optional bounded action, and bounded metadata. |
| `ClientLogBatchRequest` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/ClientLogBatchRequest.java` | Requires a non-empty list of valid entries and caps the parsed batch at 100 events. |
| `ClientLogController` | `spring-backend-microservice-template/src/main/java/com/company/microservice/adapter/in/web/clientlog/ClientLogController.java` | Optional when `platform.observability.client-logging.enabled=true`; exposes `POST /api/v1/client-logs/batch`; applies authentication inherited from the platform security chain, actor/IP limiting, batch validation, and returns HTTP 202 with no body after scheduling. |
| `ClientLogIngestionService` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/ClientLogIngestionService.java` | Runs asynchronously on the application task executor and emits one `PlatformLogEvent` per accepted item with `source=FRONTEND` and `eventType=CLIENT`, bounded fields, sanitized metadata, service/environment enrichment, and current request context. |

The Profile Service copies are under
`services/profile-service/src/main/java/com/tutornet/profile/platform/` and
`services/profile-service/src/main/java/com/tutornet/profile/adapter/in/web/clientlog/`.
The endpoint-local body guard is
`spring-backend-microservice-template/src/main/java/com/company/microservice/adapter/in/web/clientlog/ClientLogRequestSizeFilter.java`;
it rejects declared or actual bodies above the configured byte ceiling with
HTTP 413. The limiter is
`spring-backend-microservice-template/src/main/java/com/company/microservice/platform/clientlog/DefaultClientLogRateLimiter.java`;
it uses a one-minute in-memory window, prefers an actor key, otherwise a socket
IP key, and has a source default of 100 requests per minute. This is local
process protection, not a distributed quota.

The client-log request content type is `application/json`. Validation follows
the platform problem response path; oversize responses use
`application/problem+json`. The successful endpoint is HTTP 202 with no body.
No client-log idempotency key or durable queue is established.

### 2.3 Properties and request context

| Component | Exact source path | Contract evidence |
|---|---|---|
| `ObservabilityProperties` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/configuration/ObservabilityProperties.java` | Binds `platform.observability`, including slow request/method thresholds and client-logging enablement, batch, body, and message limits. |
| `RequestContext` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/context/RequestContext.java` | Fields are `requestId`, `correlationId`, `traceId`, `spanId`, `actorId`, and `locale`. |
| `RequestContextFilter` | `spring-backend-microservice-template/src/main/java/com/company/microservice/platform/web/RequestContextFilter.java` | Validates safe `X-Request-Id`/`X-Correlation-Id`, creates/falls back IDs, copies an already-available current span, writes request/correlation IDs to MDC and response headers, and clears context in `finally`. |

`requestId` identifies one inbound request. `correlationId` groups related work
and defaults to `requestId`. `traceId` and `spanId` refer to a current
Micrometer/W3C span and may be null. `actorId` is populated at the security
boundary; `locale` comes from the request locale. Request/correlation IDs are
not substitutes for W3C trace/span IDs.

The current filter does not directly prove parsing of `traceparent` or
`tracestate`; the current outbound client configuration proves custom request /
correlation propagation only. Micrometer OTEL bridge dependency presence is not
runtime proof.

## 3. CORS and W3C propagation boundary

The target cross-tier contract is: browser sampling creates/continues a W3C
context; browser requests carry valid `traceparent` and optional `tracestate`;
an approved Gateway/proxy forwards valid context; backend instrumentation
extracts/continues it and creates a server span; and backend outbound calls
inject child context.

Current CORS configuration is in
`spring-backend-microservice-template/src/main/java/com/company/microservice/platform/security/SecurityConfiguration.java`
and `SecurityProperties.java`. Allowed origins are configuration-driven by
`platform.security.cors-allowed-origins` / `CORS_ALLOWED_ORIGINS`; no literal
origin is authorized here. Committed methods are `GET`, `POST`, `PUT`, `PATCH`,
`DELETE`, and `OPTIONS`. Committed request headers are `Authorization`,
`Content-Type`, `If-Match`, `X-Request-Id`, `X-Correlation-Id`, and
`Idempotency-Key`.

`traceparent` and `tracestate` are currently absent from the committed allowed
header list. Their CORS/proxy acceptance, and any telemetry response-header
exposure, are **UNKNOWN / PENDING** and must be decided by the owning H1/H2
change and tests. No deployed origin or telemetry endpoint is invented.

## 4. Pipeline contracts

### Pipeline A — client logs to Loki/Grafana

```text
browser ClientLog DTO
  -> POST /api/v1/client-logs/batch (application/json)
  -> bounded-body filter and MVC validation
  -> ClientLogController (auth, actor/IP limit, batch ceiling)
  -> asynchronous ClientLogIngestionService
  -> LogSanitizer + PlatformLogEvent(FRONTEND, CLIENT)
  -> PlatformEventLogger / structured stdout and file
  -> node/pod collection through the OpenTelemetry Collector
  -> Loki
  -> Grafana Loki datasource and optional Tempo correlation link
```

The server DTO and endpoint are committed; a browser ClientLog implementation
was not found in the reviewed frontend evidence. Collector static values in
`infrastructure/observability/helm/otel-collector/values.yaml` declare a
DaemonSet, read-only pod-log mount, `filelog`, CRI/conditional JSON parsing,
Kubernetes metadata enrichment, `memory_limiter`, `batch`, and a Loki exporter.
They do not prove a running collector or Loki. Client-log records remain logs;
existing trace fields do not cause span creation.

### Pipeline B — browser spans to Tempo/Grafana

```text
browser distributed spans
  -> approved OTLP/HTTP receiver or approved proxy (endpoint/value UNKNOWN)
  -> Collector OTLP/HTTP receiver
  -> Collector traces pipeline and Tempo exporter
  -> Tempo OTLP receiver/storage
  -> Grafana Tempo datasource and trace-to-logs links
```

Collector and Tempo OTLP/HTTP receiver declarations are static evidence in
`infrastructure/observability/helm/otel-collector/values.yaml` and
`infrastructure/observability/helm/tempo/values.yaml`. No browser exporter,
approved public receiver/proxy, application OTLP exporter, deployed endpoint,
credential, or host/IP was found. Direct browser-to-Tempo is not an approved
substitute. Pipeline B is target-only until H1/H2 define and test the receiver
boundary.

Required browser span lifecycle (target, not committed implementation):

1. Create root/operation and network child spans only when the approved tracer
   and sampling decision permit them.
2. Inject valid W3C propagation into approved requests.
3. Record only allowlisted, low-cardinality technical attributes; never bodies,
   tokens, passwords, PII, or arbitrary headers.
4. Finish exactly once on response, network error, abort, or timeout.
5. Record bounded status/error outcome without sensitive response content.
6. Batch/export independently of business requests with bounded memory and a
   defined shutdown/page-hide behavior.

A client-log POST is not this lifecycle and must not be used as a substitute.

## 5. Configuration, sampling, batching, retry, and timeout contract

Only configuration names are recorded below; values that identify a deployed
endpoint, host, IP, origin, or credential are intentionally omitted.

| Purpose | Key/name | Status |
|---|---|---|
| Service resource | `spring.application.name` / `SERVICE_NAME` | Committed service identity input. |
| Environment | `platform.environment` | Committed enrichment input; deployment value unknown. |
| Client logging | `platform.observability.client-logging.enabled` / `CLIENT_LOGGING_ENABLED` | Committed feature switch. |
| Batch/body/message bounds | `platform.observability.client-logging.max-batch-size`, `max-body-bytes`, `max-message-length` and corresponding environment bindings | Committed bounded-ingestion surface; DTO batch maximum is 100, with source defaults for body/message limits. |
| Client-log quota | `platform.observability.client-logging.rate-limit-per-minute` | Read by the limiter; source default is 100 and it is not an `ObservabilityProperties` field. |
| Slow thresholds | `platform.observability.slow-request-threshold`, `platform.observability.slow-method-threshold` and environment bindings | Committed platform properties. |
| Server sampling | `management.tracing.sampling.probability` / `TRACING_SAMPLE_PROBABILITY` | Committed Profile Service binding. Browser sampling is UNKNOWN / PENDING. |
| CORS | `platform.security.cors-enabled`, `platform.security.cors-allowed-origins` / `CORS_ENABLED`, `CORS_ALLOWED_ORIGINS` | Configuration-driven; no origin value recorded. |
| Security | `platform.security.mode`, `platform.security.jwt-issuer-uri` / `SECURITY_MODE`, `JWT_ISSUER_URI` | Committed security inputs; no issuer value recorded. |
| Log output | `LOG_FILE`, `LOG_FILE_PATTERN`, `LOG_MAX_FILE_SIZE`, `LOG_MAX_HISTORY`, `LOG_TOTAL_SIZE_CAP` | Deployment-specific output settings; values omitted. |
| Backend HTTP client timeout | `platform.http-client.connect-timeout`, `platform.http-client.read-timeout` | Existing backend RestClient settings, not browser OTLP settings. |
| Browser/OTLP exporter | No committed browser exporter/proxy key or application OTLP exporter key found | UNKNOWN / PENDING; do not invent a key or endpoint. |

Committed/static processing limits include a 100-event client batch, bounded
body/message fields, and Collector `batch` configuration with a five-second
timeout and configured send batch size in
`infrastructure/observability/helm/otel-collector/values.yaml`. Loki and Tempo
exporters declare exporter-level `retry_on_failure`; the invalid generic
`retry` processor is not used. These are static settings only.

No browser queue, batching policy, retry schedule, queue durability,
flush-on-navigation behavior, or browser telemetry timeout is committed. The
backend HTTP-client defaults documented/tested by the template are connect two
seconds and read five seconds; they must not be presented as browser OTLP
settings. Client logs are bounded independently of server trace sampling.

## 6. Authentication, abuse protection, and privacy

- The platform default is `DENY_ALL`; `PERMIT_ALL` is restricted to local/test
  profiles and `JWT` requires a configured issuer. The client-log endpoint has
  no controller-level anonymous bypass.
- Client-log controls are authentication inheritance, actor-first or socket-IP
  limiting, one-minute in-memory counters, bounded counter cleanup, body bytes,
  event count, per-entry field limits, sanitization, and timestamp sanity.
- These controls are not a distributed edge quota. Proxy trust, concurrency,
  queue backpressure, alerting, retention, and deployment abuse policy remain
  unresolved responsibilities.
- The required privacy contract is an allowlist of bounded technical fields and
  approved low-cardinality metadata. Never emit access/refresh/bearer tokens,
  passwords, API keys, secrets, cookies, authorization values, request/response
  bodies, PII, arbitrary headers, or arbitrary browser objects.
- `LogSanitizer` currently proves key masking, control-character removal, and
  bounds, but not universal PII detection or a complete allowlist. Free-text
  messages remain a pending privacy acceptance item.

## 7. Resource, ID, and lookup conventions

The target low-cardinality resource convention is:

- `service.name`: approved service identity, normally `spring.application.name`;
- `service.namespace`: approved TutorNET namespace once deployment defines it;
- `deployment.environment`: approved environment value; and
- Kubernetes namespace/pod/container/node attributes only when supplied by
  Collector metadata enrichment.

The target W3C form is a 32-lowercase-hex trace ID and 16-lowercase-hex span ID,
with valid W3C flags and optional `tracestate`. `requestId` and `correlationId`
are separate safe application identifiers (safe characters and bounded length)
and must not be substituted for trace/span IDs.

`infrastructure/observability/helm/grafana/values.yaml` statically declares
Prometheus, Loki, and Tempo datasource UIDs, a Loki derived field matching a
32-hex `traceId` and linking to Tempo, and Tempo `tracesToLogs` with Loki,
trace/span filtering, and resource tags. Loki OTLP attribute-to-label mapping,
rendered datasource behavior, and actual trace-to-log/log-to-trace navigation
remain unverified lookup design.

## 8. Failure isolation

The target isolation contract is:

- client-log acceptance/export failure does not fail business traffic or create
  a span;
- span export failure does not block business traffic or client-log ingestion;
- asynchronous client-log scheduling remains bounded and its loss/backpressure
  is observable;
- Collector memory/buffering/retry remains bounded;
- Loki failure does not stop Tempo intake; and
- Tempo failure does not stop Loki intake.

Static evidence supports `@Async`, separate Collector logs/traces pipelines, and
separate exporter retry declarations. No application circuit breaker, loss
counter, dead-letter path, or live health proof is established.

## 9. H1/H2/H3 ownership and handoff

| Owner | Responsibility | Current status |
|---|---|---|
| H1 | Golden Backend Platform ownership: structured logging, platform log event contracts, backend ClientLog ingestion API, validation/auth/rate limiting, shared platform capabilities, and backend service adoption work. | The template and service implementations exist in reviewed backend code; H1 T02 remains **UNKNOWN / PENDING** in the local branch/merge state and must not be claimed as merged. |
| H2 | Frontend browser observability: browser instrumentation, network spans, browser error telemetry, browser ClientLog queue and batching, browser-to-approved Gateway trace propagation, and frontend tests. | No browser implementation is included in the H3 scope. Browser spans and W3C propagation remain dependent on the approved frontend/Gateway path. |
| H3 | Observability infrastructure: Prometheus, Grafana, Loki, Tempo, OpenTelemetry Collector, Kubernetes manifests, Helm values, GitOps, NetworkPolicy, Tailscale Grafana access, and static verification/handoff artifacts. | Pinned charts and local manifests have been validated; runtime telemetry and deployment remain blocked. VM2 owns H3 PVCs; VM3 retains business stateful services. |

Future handoffs must include exact paths, test evidence, and merge status. No
H1 T02 artifact is promoted into this contract.

## 10. Local and integration test plan

This is the future H1/H2/application-runtime acceptance plan. H3 local
validation evidence is summarized in `infrastructure/observability/README.md`;
none of the tests below is claimed as run by the H3 configuration work.

### Local platform and structured-log checks

1. Run the template and Profile `LogSanitizerTest` suites with cases for
   credentials, nested values, control characters, depth, bounds, and PII-like
   free text; do not claim privacy completion from key masking alone.
2. Run Profile `ClientLogIngestionServiceTest` and assert `FRONTEND`/`CLIENT`,
   actor enrichment, server receipt time, timestamp clamping, bounds,
   sanitization, and null trace/span behavior.
3. Run `ClientLogControllerTest` and
   `ClientLogRequestSizeFilterTest` for JSON content type, 202, validation,
   413/429 problem responses, actor/IP keys, declared/actual body limits,
   replay, non-target bypass, and no raw `X-Forwarded-For` trust.
4. Add/run a CORS preflight test for a configured approved origin and
   `Content-Type`, `Authorization`, `traceparent`, `tracestate`,
   `X-Request-Id`, and `X-Correlation-Id`; current omission of W3C headers must
   remain visible as a contract failure until its owner changes it.
5. Run context, HTTP access, and execution tracing tests to prove log events can
   reference an existing span without creating one. Run startup security tests
   to preserve production `DENY_ALL` and prevent accidental public telemetry.
6. Feed the static fixture
   `infrastructure/observability/tests/fixtures/profile-service-log.json`
   through parser checks and run
   `infrastructure/observability/tests/verify-observability.ps1`; record both as
   static-only.
7. Validate Collector file matching, CRI/JSON parsing, metadata enrichment,
   memory limiter, batch, retry, and pinned chart render only after chart/schema
   inputs are available.

### Integration and end-to-end checks

1. Use a controlled browser fixture to exercise sampled and unsampled network
   spans and verify valid W3C propagation through the approved proxy/Gateway to
   the backend server span.
2. Send one client-log batch carrying the same request context and verify Loki
   receives a log reference while Tempo receives only actual browser/backend
   spans; assert no client-log event creates a span.
3. Exercise response, network error, abort, timeout, retry, page-hide, and
   shutdown paths; assert bounded queues and business-operation isolation.
4. Through the approved internal Grafana path, verify trace-to-Loki and
   Loki-derived-trace-to-Tempo lookup only after receiver, labels, and
   datasources are deployed and verified.
5. Test multiple actors/IPs, malformed/oversized bodies, unauthenticated
   requests, disallowed origins, invalid W3C headers, and NetworkPolicy
   isolation.
6. Verify Profile deployment composition, image, ConfigMap/Secret references,
   namespace, security mode, metrics access, OTLP exporter/agent, and policy
   exceptions before any telemetry success claim.

## 11. Acceptance boundary

### Static/config-only acceptance

This H3 delivery may be accepted only as a static/configuration review when it records
exact paths for the named H2 types, distinguishes client logs from spans,
describes Pipeline B as a target with its receiver/proxy and keys still
unknown, records content type/CORS/W3C gaps, sampling and bounded processing,
auth/rate/privacy controls, resource/ID/lookup conventions, failure isolation,
H1/H2/H3 ownership with H1 T02 **UNKNOWN / PENDING**, the local/integration
plan, and the blocker ledger below. It must not claim live telemetry.

### Blocked runtime acceptance

Local checks cannot establish cluster admission, PVC binding/durability,
receiver reachability, Loki OTLP compatibility, Profile deployment
composition/image/config/namespace/security,
application OTLP or approved browser proxy, W3C browser/Gateway/backend
propagation, CORS enforcement, NetworkPolicy/rate limits, stdout/file collection
to Loki, OTLP traces to Tempo, Grafana navigation, retention/retry behavior,
or any live telemetry success.

## 12. Current blockers and non-claims

| Blocker | Current evidence/status |
|---|---|
| Local-path capacity and durability | The owner-approved VM2 PVC requests total 54Gi, with an approximately 75Gi free-disk planning target. StorageClass availability, PVC binding, and node/disk recovery remain deployment preflight items. VM3 is not a storage backend or assumed K3s node. |
| Tailscale access prerequisite | The Ingress/ProxyGroup API was checked against the official Operator 1.104.4 chart. Operator installation/RBAC, MagicDNS/HTTPS, and explicit owner-approved Tailnet ACLs/Grants are not configured by H3. No Funnel is used. |
| Profile deployment | Root composition, non-placeholder image, matching ConfigMap/Secret, namespace binding, and deployable workload remain unresolved. |
| Profile security/metrics | Profile scrape is disabled with `PENDING_DISABLED_PROFILE_SCRAPE`; its target and `/actuator/prometheus` path are preserved as desired-state text. No Prometheus egress or Profile Service ingress exception is configured. Default `DENY_ALL` and staging default-deny leave metrics access blocked pending an approved integration contract. |
| Profile OTLP | No application exporter, OTLP endpoint, or application/sidecar/DaemonSet telemetry agent is configured. Pipeline B is target-only. |
| W3C/browser/Gateway | Current evidence proves custom request/correlation IDs, not end-to-end W3C propagation. CORS omits W3C headers; H1 T02 is unmerged and **UNKNOWN / PENDING**. |
| Privacy allowlist | Key masking and bounds exist; a complete allowlist and PII guarantee are not proven. |
| No live cluster | No Kubernetes API, Argo sync, Helm install, policy enforcement, scrape, log, trace, receiver, or Grafana runtime proof was performed. |
| SCM | Commit/push/PR state is reported separately from this static architecture contract. |

The resulting handoff is locally validated static desired state, not
deployment-ready. No generated MagicDNS FQDN, IP, API CIDR, origin, credential,
token, secret, live ingestion, H1 T02 merge, deployment, Argo sync, or runtime
acceptance is claimed.
