# VM1 HAProxy request matrix

This matrix records the evidence boundary for the current Phase 1 static baseline. HAProxy is configured as an opaque L4 TCP passthrough; it does not assert HTTP responses or downstream routing behavior. Every row that would require a live request is **NOT_RUN** in Phase 1. Phase 2 is **NOT_AUTHORIZED**, so live evidence is **UNKNOWN**.

| Scenario | Expected owner or behavior | Phase 1 status | Phase 2 evidence |
|---|---|---|---|
| Valid host/path | Traefik and the Gateway own Host/path matching after TCP passthrough; HAProxy does not inspect either field. | `NOT_RUN` | `UNKNOWN` — authorized request capture for each expected host/path is required. |
| HTTP 200 | Traefik, Gateway, or the selected backend owns a successful HTTP response; HAProxy only carries the TCP stream. | `NOT_RUN` | `UNKNOWN` — response evidence and route ownership are required. |
| HTTP 301/302 redirects | Traefik owns HTTP-to-HTTPS or other redirect policy; HAProxy does not generate redirects. | `NOT_RUN` | `UNKNOWN` — capture both redirect status and `Location` under an authorized Phase 2 test. |
| HTTP 401 | Gateway or backend authentication policy owns the response. | `NOT_RUN` | `UNKNOWN` — authenticated and unauthenticated request evidence is required. |
| HTTP 403 | Gateway, backend, or downstream policy owns authorization denial. | `NOT_RUN` | `UNKNOWN` — policy-specific denial evidence is required. |
| HTTP 404 | Traefik, Gateway, or backend route ownership must be identified; HAProxy has no HTTP route table. | `NOT_RUN` | `UNKNOWN` — route-miss evidence is required. |
| HTTP 429 | Gateway or backend rate limiting owns the response and retry guidance. | `NOT_RUN` | `UNKNOWN` — controlled rate-limit evidence is required. |
| HTTP 502 | The component that cannot obtain a usable upstream response owns the status; HAProxy may expose only a TCP failure when its configured upstream cannot be connected. | `NOT_RUN` | `UNKNOWN` — distinguish downstream 502 generation from a TCP connect failure. |
| HTTP 503 | Traefik, Gateway, or backend availability policy owns the response; no HAProxy HTTP status behavior is configured. | `NOT_RUN` | `UNKNOWN` — controlled unavailable-service evidence is required. |
| HTTP 504 | The component applying an HTTP gateway timeout owns the response; current HAProxy behavior is TCP passthrough with provisional client/server timeouts. | `NOT_RUN` | `UNKNOWN` — timeout-source evidence and approved timing values are required. |
| TLS/SNI | TLS is passed through to Traefik, which owns certificate selection and SNI handling; HAProxy has no TLS or certificate directives. | `NOT_RUN` | `UNKNOWN` — authorized SNI/certificate observations for each hostname are required. |
| WebSocket | The TCP stream is protocol-transparent; Traefik, Gateway, and the application own upgrade and heartbeat behavior. | `NOT_RUN` | `UNKNOWN` — an authorized upgrade and long-lived connection test is required. |
| SSE | The TCP stream is protocol-transparent; downstream components own event framing and heartbeat behavior. | `NOT_RUN` | `UNKNOWN` — an authorized streaming-duration test is required. |
| Upload/body limit | Traefik, Gateway, or the backend owns request-body limits; no HAProxy body-size policy is configured. | `NOT_RUN` | `UNKNOWN` — approved boundary-size and rejection evidence is required. |
| Forwarded headers | HAProxy does not inspect, inject, strip, or trust `Forwarded` / `X-Forwarded-*`; the end-to-end trust chain remains unresolved. | `NOT_RUN` | `UNKNOWN` — an agreed trust design and captured header chain are required. |
| Upstream unavailable | HAProxy performs TCP `check` probes and has no Phase 1 failover path; a live result could be a connection or health-check failure rather than an HTTP status. | `NOT_RUN` | `UNKNOWN` — authorized failure injection and recovery evidence are required. |
| Replay-safe requests | HAProxy does not retry non-idempotent traffic; any replay-safe retry policy must be owned and proven by the downstream layer. | `NOT_RUN` | `UNKNOWN` — an approved idempotency/replay test is required before any retry claim. |

No live request was executed for this matrix. It contains no claim that any host, path, status, protocol, upstream, or header chain is reachable or working in a live environment.
