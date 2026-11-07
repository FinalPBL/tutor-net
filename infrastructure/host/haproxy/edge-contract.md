# TutorNET OPS-VM1 Edge Contract — Phase 1

## Status

| Field | Value |
|---|---|
| **Contract status** | `PHASE1_BLOCKED` |
| **Phase 2** | `NOT_AUTHORIZED` |
| **Branch** | `ops-vm1-phase1-delivery` |
| **Baseline origin/dev** | `977519c5a90b72ca494fa50746389247eabd472c` |

No secrets and no live environment claims are present in this document.

---

## Traffic Flow (ASCII)

```
Client
  |
  | TCP :80 / TCP :443
  v
HAProxy VM1          (L4 TCP passthrough — opaque)
  |
  | TCP passthrough
  v
Traefik VM2 NodePort [UNKNOWN]
  |
  | TLS termination (Traefik only)
  | HTTP→HTTPS redirect (Traefik only)
  v
Spring Cloud Gateway VM2 [NOT IMPLEMENTED]
  |
  | HTTP (internal)
  v
Backend Service
```

---

## Trust / TLS / Header Model

| Concern | Decision |
|---|---|
| HAProxy role | Opaque L4 TCP passthrough only |
| TLS termination | Traefik (VM2) exclusively |
| HTTP→HTTPS redirect | Traefik (VM2) exclusively |
| HAProxy header inspection | **Never** — HAProxy does not inspect HTTP |
| HAProxy header stripping | **Never** |
| HAProxy header injection | **Never** |
| HAProxy header trust | **Never** |
| `Forwarded` / `X-Forwarded-*` client claims | **Untrusted** |
| PROXY protocol | `DEC` — not agreed yet |
| Client IP provenance | **Not established** |

---

## Health Checks

| Concern | Decision |
|---|---|
| HAProxy check type | Current template uses TCP connect checks with `inter 5s`, `fall 3`, and `rise 2` |
| What HAProxy health proves | Listener reachability on VM2 only; live health is `UNKNOWN` |
| Traefik readiness | VM2 responsibility |
| Traefik routing health | VM2 responsibility |
| Gateway readiness | VM2 responsibility |

---

## WebSocket / SSE

| Concern | Decision |
|---|---|
| Protocol transparency | TCP passthrough is fully protocol-transparent (WebSocket and SSE pass through) |
| Idle timeout | `DEC` — must exceed application heartbeat interval (not yet agreed) |
| Upload / body size limits | Owned by Traefik, Gateway, and backend service — not HAProxy |

---

## Timeouts

The current template defaults are `connect 5s`, `client 60s`, `server 60s`, and `tunnel 1h`. Final values remain `DEC` pending an agreed stream heartbeat and SRE timeout budget.

| Directive | Template default | Final status |
|---|---:|---|
| `timeout connect` | `5s` | `DEC` pending SRE agreement |
| `timeout client` | `60s` | `DEC` pending SRE agreement |
| `timeout server` | `60s` | `DEC` pending SRE agreement |
| `timeout tunnel` | `1h` | `DEC` pending stream-heartbeat/SRE agreement |
| `hard-stop-after` | `30s` | `DEC` pending final drain budget |

---

## Failure Model

| Concern | Decision |
|---|---|
| Path redundancy | Single L4 path — no HA |
| L4 retry | No retry of non-idempotent traffic |
| Backend unavailability | Results in TCP connect failure or health-check failure only |
| Failover | None in Phase 1 |

---

## Logging

| Concern | Decision |
|---|---|
| HAProxy logging | Syslog — TCP connection events only |
| HTTP access logging | Traefik owns JSON access log |
| HTTP status code logging | HAProxy does **not** log HTTP status codes |

---

## Drain / Graceful Stop

| Concern | Decision |
|---|---|
| Graceful stop | Bounded graceful-stop required; duration `DEC` |

---

## VM2 Input Checklist

The following information is required from the VM2 operator before this contract
can be fully resolved. Items are listed in dependency order.

1. **VM2 public / reachable address or hostname** — not assumed from Git desired config.
2. **Traefik HTTP and HTTPS NodePort or service endpoint** — not assumed from Git desired config.
3. **VM1 egress source address expected by VM2** — required for VM2 source-restrict firewall policy.
4. **Traefik PROXY-protocol acceptance confirmation** — required before PROXY protocol `DEC` is resolved.
5. **Header sanitization design** — which `Forwarded` / `X-Forwarded-*` headers Traefik strips, sets, or forwards to Gateway.
6. **X-Forwarded chain design** — full trust chain from HAProxy ingress to backend service.
7. **Gateway technology, route definitions, and health path** — Spring Cloud Gateway version, routes, and readiness/liveness endpoints.
8. **SNI / hostname / DNS** — which hostnames are expected at Traefik TLS; DNS ownership.
9. **Certificate / ACME ownership and renewal procedure** — who owns the cert lifecycle; ACME challenge type; renewal automation.
10. **`externalTrafficPolicy` and node placement** — Kubernetes NodePort traffic-policy setting and which node(s) Traefik runs on.
11. **VM2 source-restrict firewall policy** — whether VM2 accepts traffic only from VM1 egress address; policy details.

---

## Open Decisions Summary

| ID | Topic | Status |
|---|---|---|
| DEC-01 | PROXY protocol version and acceptance by Traefik | `DEC` |
| DEC-02 | Client IP provenance and X-Forwarded chain | `DEC` |
| DEC-03 | Idle / tunnel timeout values | `DEC` |
| DEC-04 | Graceful-stop duration | `DEC` |
| DEC-05 | VM2 Traefik endpoint (address + ports) | `DEC` |
| DEC-06 | VM1 egress address registered with VM2 firewall | `DEC` |

---

*No secrets. No live environment claims. All `[UNKNOWN]` and `[NOT IMPLEMENTED]`
markers reflect the actual state of knowledge at the fetched `origin/dev`
baseline `977519c5a90b72ca494fa50746389247eabd472c`.*
