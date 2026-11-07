# VM1 HAProxy edge

**Status: `PHASE1_BLOCKED`
**Phase 1:** offline preparation, review, and tests only
**Phase 2:** `NOT_AUTHORIZED`

HAProxy is the host-level edge component owned by VM1. This README describes the
Git contract; it is not evidence of a live listener, route, certificate, or
reachable upstream.

## Desired traffic flow

```text
Client
  |
  v
HAProxy VM1 (:80 / :443)
  |
  v
Traefik VM2 (verified endpoint required)
  |
  v
Planned Spring Cloud Gateway VM2
  |
  v
Backend Service
```

The VM2 address, interface, listener ports, DNS/SNI names, Gateway deployment,
route, and health endpoint are currently **UNKNOWN**. The `30080` and `30443`
NodePorts in the checked-in Traefik values are Git desired configuration only;
they are not live endpoint evidence and must not be used as VM2 facts without
owner verification.

## Edge contract

- HAProxy uses strict **TCP passthrough**. It does not inspect or transform HTTP.
- Traefik VM2 owns TLS termination, SNI/certificate selection, ACME/certificate
  renewal, the HTTP-to-HTTPS redirect, HTTP status behavior, and HTTP security
  headers.
- HAProxy has no certificate or private-key material and must not terminate TLS.
- HAProxy does not add, remove, trust, or rewrite `Forwarded`,
  `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Forwarded-Host`, or other HTTP
  headers. A PROXY-protocol/client-IP design requires an explicit VM2 agreement
  and matching Traefik/Gateway configuration before it can be introduced.
- Health checks are TCP-connect checks only. They prove listener reachability,
  not TLS, routing, Gateway readiness, or backend health.
- WebSocket and SSE bytes pass through transparently. Their heartbeat and
  application semantics belong downstream of HAProxy.
- Upload and request-body limits belong to Traefik, the planned Gateway, and the
  destination service. HAProxy does not claim an HTTP body limit in TCP mode.
- The configured tunnel/idle timeout must exceed the agreed stream heartbeat;
  its final value is a VM2/SRE contract input, not a live guarantee.
- There is currently one edge path and one documented Traefik replica. This is
  not high availability and no failover target, VIP, VRRP, or second HAProxy is
  implied.
- HAProxy must not retry opaque requests: replaying a non-idempotent request can
  duplicate its effect.

## Configuration source and offline validation

`haproxy.cfg` is an Ansible/Jinja source template, not a rendered HAProxy
configuration. It requires typed VM1 bind and VM2 upstream variables supplied by
an operator-owned inventory. Do **not** pass the Jinja source directly to
`haproxy -c`.

Use the Ansible role/playbook under `ansible/` to render a staged configuration.
The rendered file must be validated with the target `haproxy -c` command before
it replaces `/etc/haproxy/haproxy.cfg`. The apply flow must create a backup and
perform a graceful reload only after syntax validation. Ansible check mode and
static tests are preparation evidence, not proof of a live deployment.

When the role/playbook is present and the required variables have been supplied
and approved, the intended operator workflow is:

```bash
ansible-playbook --syntax-check -i <approved-inventory> ansible/site.yml
ansible-playbook --check --diff -i <approved-inventory> ansible/site.yml
ansible-playbook -i <approved-inventory> ansible/site.yml
```

The placeholders above are deliberately not executable deployment instructions
for this Phase 1 checkout. No inventory containing a real host, VM2 endpoint,
credential, certificate, or private key belongs in Git.

## Phase 1 safety boundary

Phase 1 may inspect repository state, render synthetic/test-only inputs, run
offline tests, and review the generated configuration. It must not:

- SSH to a VM or run a remote command;
- reload/restart HAProxy or copy a file to a host;
- change firewall rules, Netplan, NICs, routes, SSH, or Tailscale;
- expose management, Argo CD, Kubernetes API, observability, or data services;
- claim a successful HTTP/HTTPS, WebSocket, SSE, TLS, certificate, or upstream
  request across VM1 and VM2.

Phase 2 remains `NOT_AUTHORIZED` until the owner supplies the approved runner,
exact PR/SHA, target identity and pinned host key, VM2 endpoint/trust contract,
backup and rescue evidence, rollback procedure, approval ID, and time window.
Validate and back up before every reload; if health checks fail, restore the
last known-good configuration using the approved rollback procedure and stop.

## GitOps boundary

HAProxy is host-level infrastructure and is outside Argo CD reconciliation. A
change merged to the Kubernetes `dev` branch does not itself prove that this
host configuration was applied. Argo sync state is not established by this
checkout. Review this desired configuration through Git and perform any later
host application only through the separately authorized Phase 2 process.
