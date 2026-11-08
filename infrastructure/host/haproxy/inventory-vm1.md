# HAProxy Evidence Inventory — ops-vm1-edge

**Status:** PHASE1_BLOCKED
**Phase 2:** NOT_AUTHORIZED
**Branch:** ops-vm1-phase1-delivery
**Baseline HEAD:** 977519c5a90b72ca494fa50746389247eabd472c
**origin/dev SHA:** 977519c5a90b72ca494fa50746389247eabd472c
**Historical DOCX:** `D:\\tutor-net-ops-kit\\reference\\TutorNet_DevOps_IaC_Audit_Migration_Agent_Runbook_2026-11-06.docx` (read as HIST only)

---

## GIT Facts (confirmed from repository)

| Item | Value |
|---|---|
| Phase 1 template bind defaults | :80 / :443 (Ansible defaults only; live listeners UNKNOWN) |
| Current HAProxy backend target | No fixed Git target; the template requires `haproxy_traefik_http_host`/`haproxy_traefik_http_port` and `haproxy_traefik_https_host`/`haproxy_traefik_https_port`; live endpoint UNKNOWN |
| Historical baseline (not current/not live) | 192.168.1.10:30080 / 192.168.1.10:30443 (literal IP) |
| Desired state (Traefik / Git) | NodePorts 30080 / 30443 (Git desired values only; not live evidence) |
| Desired HTTP→HTTPS redirect | yes |
| Desired TLS termination | Traefik VM2 owns it; HAProxy remains TCP passthrough |
| Desired JSON logs | yes |
| Desired replicas | 1 |
| HAProxy placement | host (outside Argo / outside Kubernetes) |

---

## Historical Documentation

| Source | Status |
|---|---|
| Single-VM network docs (DOCX) | read; historical only |
| HIST evidence | IPs, NICs, ports and service placement are not live facts |

---

## Live State

| Item | Status |
|---|---|
| Any live observation | none — no live queries performed |

---

## UNKNOWN (Phase 1 blocking gaps)

| Unknown | Detail |
|---|---|
| VM identities | not confirmed |
| Network interfaces | not confirmed |
| Routing table | not confirmed |
| Firewall rules | not confirmed |
| Tailscale presence / config | not confirmed |
| Service endpoints | not confirmed |
| Reachability between VMs | not confirmed |
| DNS resolution | not confirmed |
| TLS certificates (CA, paths) | not confirmed |
| Gateway resource definitions | not confirmed |
| HTTPRoute / TLSRoute definitions | not confirmed |
| Argo CD sync status | not confirmed |

---

## Deferred Decisions

| Decision | Status |
|---|---|
| VM2 upstream / trust contract | NOT_AUTHORIZED — deferred to Phase 2 |

---

## Security / Secrets Statement

This inventory contains **no secrets, credentials, keys, tokens, or passwords**.
All values are sourced exclusively from repository metadata and git-visible configuration.
No live system state has been observed or claimed.
