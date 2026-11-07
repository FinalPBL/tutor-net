# OPS1 VM1 Phase 2 Operator Handoff

**Status: `NOT_AUTHORIZED`; this runbook does not authorize SSH, firewall
changes, service installation, reload, cutover, DNS, or public HTTPS.**

## Preconditions and owner evidence

1. Record the owner-approved VMware VM1 identity, hostname, NIC MACs, current
   addresses/routes, and pinned SSH/Tailscale host fingerprint.
2. Confirm an independent VMware console or approved rescue path and its owner.
3. Confirm the exact approved commit/SHA, maintenance window, operator account,
   sudo scope, rollback owner, and approval/change ID.
4. Obtain VM2's verified Traefik address/listener ports, VM1 source restriction,
   SNI hostnames, TLS termination/redirect owner, and health-check expectation.
5. Confirm certificates and ACME ownership belong to Traefik; HAProxy must not
   receive certificate or private-key material for this TCP-passthrough design.

## Preflight and staged validation

Capture redacted `ip -br addr`, `ip route`, `ss -lntup`, package/version,
systemd state, active HAProxy configuration hash, firewall state, disk space,
and management-path checks. Never print secrets, private keys, kubeconfig data,
or tokens. Render from an approved inventory into a temporary file and run:

```text
ansible-playbook --syntax-check -i <approved-inventory> ansible/site.yml
ansible-playbook --check --diff -i <approved-inventory> ansible/site.yml
haproxy -c -f <rendered-staged-config>
```

Do not continue if placeholders remain, the source is not the approved SHA,
the target identity differs, validation fails, or management access is not
independently recoverable.

## Controlled activation and rollback

Back up the active config and record its hash. Apply only the validated staged
config, then perform a graceful reload. Never use a routine hard restart.
Immediately verify listeners, TCP health checks, logs, management access, and
the expected VM1-to-VM2 path. If any check fails, stop and restore the known-
good backup, validate it, gracefully reload, and record the event. Do not
change firewall/NIC/routes as an improvised recovery action.

## End-to-end acceptance

Only after each owner approves the boundary, test Client → VM1 → VM2 Traefik →
Gateway → an implemented backend → an authorized VM3 dependency. Capture
sanitized status, SNI/certificate identity, redirect ownership, trusted-header
behavior, WebSocket/SSE behavior, failure response, trace/request ID, and
rollback evidence. A synthetic fixture or TCP connect proves none of these
runtime properties.

## Stop conditions

Stop for any unknown host identity, unapproved endpoint/port, missing console
rescue, certificate ambiguity, Proxy Protocol mismatch, unexpected public
management/data exposure, failed syntax/health check, broken Tailnet access,
or any request to bypass Git review or apply Phase 1 source directly.
