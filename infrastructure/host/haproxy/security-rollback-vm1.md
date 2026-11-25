# TutorNET OPS-VM1 Edge — HAProxy Security Review & Rollback Plan

## Status

| Phase | Status |
|-------|--------|
| Phase 1 | **PHASE1_BLOCKED** |
| Phase 2 | **NOT_AUTHORIZED** |

Phase 2 is not authorized to proceed until every BLOCKER finding below is resolved and
re-reviewed. No live environment was accessed during this review. The findings below
separate the original baseline from the current Phase 1 working tree; they do not establish
runtime state. All evidence is from static repository inspection only.

---

## Scope & Disclaimers

- **No live claims.** This review contains no assertions about runtime state, live traffic,
  or actual firewall rules. All findings derive from static inspection of Git-tracked
  configuration files.
- **No secrets.** This document contains no credentials, private keys, certificates, tokens,
  or any other secret material.

---

## Security Findings — Static Review

### BASELINE FINDING — Bind Address: All Interfaces (HIGH; resolved in Phase 1 template)

**Baseline finding:** The original HAProxy configuration bound on `*:80` and `*:443`,
which would listen on all available network interfaces. That baseline was unsafe because
intentional public interfaces and OS/firewall restrictions were not evidenced.

**Current Phase 1 state:** The Jinja template no longer carries a wildcard bind or a bind
address default. It requires an explicit operator-supplied bind variable before rendering.
This resolves the source-template finding, but it does not prove the correct live VM1
interface or address.

**Open blocker:** The live public bind/interface, management and Tailscale interfaces, and
host firewall behavior remain UNKNOWN and must be verified and approved before Phase 2.
The Phase 1 change does not manage or apply firewall, NIC, route, SSH, or Tailscale state.

---

### BASELINE FINDING — Hard-Coded Upstream IP `192.168.1.10` (HIGH; resolved in Phase 1 template)

**Baseline finding:** The original HAProxy configuration hard-coded `192.168.1.10` for the
upstream listeners. That value was historical/unverified and created silent
misconfiguration risk during address or topology changes.

**Current Phase 1 state:** The Jinja template no longer carries a concrete upstream address,
private IP, DNS name, or NodePort default. It requires typed, operator-supplied VM2 endpoint
variables before rendering. This resolves the source-template finding only.

**Open blocker:** The live VM2 identity, address/DNS, listener ports, routes, reachability,
and source allowlist remain UNKNOWN. The endpoint must be verified and accepted by the VM2
owner before any Phase 2 render/apply.

---

### OPEN GAP — Source-Restricted Backend (BLOCKER)

**Finding:** The Phase 1 template requires an explicit VM2 endpoint, but HAProxy alone is
not a substitute for host firewall policy. The live source/destination path and firewall
rules enforcing VM1 → VM2-only egress are not evidenced.

**Risk:** A misconfigured or adversarially altered endpoint could route traffic to an
unintended host. VM1 must egress only to the approved VM2 Traefik listeners.

**Required Action (BLOCKER — Phase 2 prerequisite):** Obtain the VM2 endpoint and source
allowlist from the VM2 owner, then review an explicit source/destination firewall design.
Phase 1 does not apply iptables/nftables, Netplan, NIC, route, or other network changes.

---

### OPEN GAP — Management/Admin Port Restriction Not Documented (MEDIUM)

**Finding:** There is no documented policy for HAProxy's stats socket or admin port (if
enabled). It is unclear whether the stats endpoint is exposed, on which interface, and
whether it is access-controlled.

**Risk:** An exposed stats/admin socket can reveal backend health, connection counts, and
allow runtime configuration changes.

**Required Action:** Document whether the stats socket is enabled. If enabled, restrict
to `127.0.0.1` or the Tailscale interface only. Add this to the deployment runbook.

---

### OPEN GAP — No Tailscale/SSH Firewall Design (MEDIUM)

**Finding:** The repository contains no documented firewall design for Tailscale or SSH
access to OPS-VM1. It is unknown which interfaces accept SSH, whether Tailscale ACLs
are configured, and whether the management plane is separated from the data plane.

**Risk:** SSH or management access over the same NIC as public traffic increases blast
radius during NIC reconfiguration (see also Phase 2 safety rule in Rollback Plan).

**Required Action:** Document the Tailscale ACL policy and SSH bind interface before
Phase 2. This is prerequisite for the Phase 2 safety rule to be verifiable.

---

### OPEN GAP — No Credential/Secret in Config (COMPLIANT)

**Finding:** Static review confirms no credentials, tokens, passwords, or private key
material are present in the HAProxy configuration file tracked in Git.

**Status:** COMPLIANT. No action required for this item.

---

### OPEN GAP — Certificate Material Absent from Config (COMPLIANT)

**Finding:** TLS certificate and key material are not present in the HAProxy configuration.
TLS termination is owned by Traefik on VM2. HAProxy on VM1 operates as a TCP passthrough
(or L4 proxy), delegating TLS to Traefik.

**Status:** COMPLIANT given the stated architecture. This must be re-evaluated if the
architecture changes such that HAProxy is expected to terminate TLS on VM1.

---

### OPEN DECISION — PROXY Protocol Not Agreed: Header Spoofing Undefined (HIGH)

**Finding:** It is not documented whether PROXY protocol is enabled on the HAProxy →
Traefik path. If HAProxy sends PROXY protocol headers and Traefik trusts them, any
client that can reach HAProxy can inject arbitrary `X-Forwarded-For` or real-IP claims.
Conversely, if PROXY protocol is not sent but Traefik expects it, real client IP is lost.

**Risk:** Without a defined and enforced PROXY protocol agreement, client IP attribution
is undefined and potentially spoofable.

**Required Action (Phase 1 gate):** Document the explicit PROXY protocol decision:
enabled or disabled, on which frontend/backend sections, and what Traefik is configured
to accept. Both sides must agree.

---

### OPEN DECISION — Future PROXY Protocol Source Trust (HIGH / DEC)

**Finding:** Phase 1 intentionally emits neither `send-proxy` nor `send-proxy-v2`, and
accepts neither `accept-proxy` nor `accept-proxy-v2`. PROXY protocol is therefore not
part of the current HAProxy path, and the VM2 source-trust question is not a current
HAProxy-path blocker. The current Phase 1 path remains opaque TCP passthrough.

If a future, separately approved VM1/VM2 contract enables PROXY protocol, Traefik on
VM2 must accept it only from the verified VM1 HAProxy source address and must coordinate
forwarded-header sanitation with the Gateway. The VM2 Git configuration does not yet
evidence that future acceptance or source restriction.

**Risk:** Without that future agreement and source restriction, any host able to reach
the Traefik entrypoint could inject spoofed client-IP provenance and compromise
IP-based controls or audit-log integrity.

**Required Action (HIGH / DEC — future VM2 contract):** Before any future PROXY-protocol
change, record the protocol version, VM1 source restriction, Traefik acceptance, and
Gateway/header trust behavior. This is a VM2/VM1 coordination decision, not a current
Phase 1 HAProxy path. Phase 2 remains unauthorized until the applicable contract is
approved and reviewed.

---

### OPEN GAP — Argo CD Dev `selfHeal` May Auto-Deploy on Merge (DEC/BLOCKER)

**Finding:** The Argo CD Application manifest for the dev environment has `selfHeal`
enabled. Any merge to the tracked branch will trigger an automatic reconciliation and
deployment without a manual promotion gate.

**Risk:** A configuration change merged to the dev branch (including security fixes being
staged) may be automatically applied to a running environment before review is complete.
This can also cause rollback attempts to be overwritten by Argo's reconciliation loop.

**Required Action (DEC/BLOCKER — coordination required):** The Kubernetes owner must
confirm the intended `selfHeal` policy and coordinate any Traefik/Kubernetes rollback
through the corresponding approved Git revision. This VM1 document does not direct an
operator to disable `selfHeal`, and Argo does not reconcile the HAProxy host config.
Resolve the Kubernetes rollback policy before Phase 2; a manual Kubernetes rollback may
otherwise be overwritten by the tracked branch's Argo reconciliation.

---

## Rollback Plan

### Pre-Apply Backup

Before applying any change to the HAProxy configuration on OPS-VM1:

1. **Back up the current configuration:**
   ```
   cp /etc/haproxy/haproxy.cfg /etc/haproxy/haproxy.cfg.known-good-<YYYYMMDD-HHMM>
   ```
2. **Retain the known-good copy** in a location not subject to Argo CD reconciliation
   (e.g., `/root/haproxy-backups/`) so it cannot be overwritten by an automated sync.
3. **Record the backup path** in the deployment log for this change window.

### Validation Before Reload

Before issuing any reload:

```
haproxy -c -f /etc/haproxy/haproxy.cfg
```

- If the validation **passes**: proceed to graceful reload (see below).
- If the validation **fails**: **abort immediately.** Do not reload. Retain the backup.
  Investigate the configuration error. Do not attempt a live apply of an invalid config.

### Graceful Reload (not hard restart)

When validation passes, reload HAProxy gracefully to preserve in-flight connections:

```
systemctl reload haproxy
# or, if using the socket directly:
haproxy -f /etc/haproxy/haproxy.cfg -sf $(cat /var/run/haproxy.pid)
```

**Never use `systemctl restart haproxy`** for a routine config change. A hard restart
drops all in-flight connections and introduces a brief service interruption. Graceful
reload is always preferred.

### Rollback Procedure

If a problem is detected after a reload:

1. Copy the known-good backup back to the active path:
   ```
   cp /etc/haproxy/haproxy.cfg.known-good-<YYYYMMDD-HHMM> /etc/haproxy/haproxy.cfg
   ```
2. Validate the restored configuration:
   ```
   haproxy -c -f /etc/haproxy/haproxy.cfg
   ```
3. If validation passes, perform a graceful reload:
   ```
   systemctl reload haproxy
   ```
4. **Test TCP reachability** immediately after rollback:
   - Confirm the expected frontend ports respond.
   - Confirm backend health checks pass.
   - Confirm no unexpected interfaces are newly exposed.
5. Record the rollback event, timestamp, and reason in the deployment log.

### Argo CD Reconciliation During Rollback

The HAProxy host configuration is outside Argo CD reconciliation. A manual rollback
of `/etc/haproxy/haproxy.cfg` on VM1 is therefore not overwritten by Argo CD.

Kubernetes and Traefik manifest rollback is a separate operation. The Git Argo
Application tracks the Kubernetes `dev` revision with `selfHeal` enabled, so any
Traefik/Kubernetes rollback must be coordinated with the Kubernetes owner and the
corresponding Git revision. This document does not provide an Argo command or direct
an operator to disable `selfHeal`.

### Phase 2 Safety Rule — NIC Change SSH Prohibition

**Never perform a rollback or configuration change via SSH if the SSH connection routes
over the same NIC that is being reconfigured.**

Specifically: if Phase 2 involves changes to network interface binding, firewall rules,
or IP address assignment on the NIC currently carrying the SSH session, the SSH connection
will be lost mid-apply with no path to recovery over that channel.

**Before any Phase 2 NIC-affecting change:**
- Confirm an independent out-of-band access path exists (Tailscale on a separate
  interface, IPMI/console, or physical access).
- Verify that out-of-band path is functional before beginning.
- Do not begin Phase 2 NIC changes over an SSH session on the affected NIC.

This rule is non-negotiable and is a prerequisite for Phase 2 authorization.

---

## Summary of Blockers and Decisions (Phase 1 Must Resolve Before Phase 2)

| ID | Severity | Item | Owner | Current status |
|----|----------|------|-------|----------------|
| B1 | BLOCKER | VM1 → VM2 source restriction is not evidenced; firewall/endpoint allowlist remains a Phase 2 prerequisite | VM1 + VM2 | OPEN / UNKNOWN |
| B2 | HIGH / DEC | Future PROXY-protocol source trust and acceptance, if a later contract enables it | VM2 | OPEN DECISION; not a current HAProxy path |
| B3 | DEC | Argo `selfHeal` affects Kubernetes/Traefik integration rollback only; it does not reconcile host HAProxy | Ops/Arch | OPEN / coordination required |
| H1 | HIGH | Wildcard bind in the original baseline | VM1 | RESOLVED_IN_PHASE1_TEMPLATE; live interface verification UNKNOWN |
| H2 | HIGH | Hard-coded upstream IP in the original baseline | VM1 | RESOLVED_IN_PHASE1_TEMPLATE; live endpoint verification UNKNOWN |
| H3 | HIGH / DEC | Forwarded-header and PROXY-protocol agreement | VM1 + VM2 | OPEN DECISION |
| M1 | MEDIUM | Management/admin port restriction undocumented | VM1 | OPEN |
| M2 | MEDIUM | Tailscale/SSH firewall design absent | VM1 + Ops | OPEN |

Phase 2 is **NOT_AUTHORIZED** until the applicable blockers and decisions are closed or
formally accepted by the owner with documented risk ownership.

---

*Document generated by static review only. No live system access was performed.
No secrets or credentials are present in this document.*
