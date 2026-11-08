# TutorNET OPS-VM1 Edge Phase 1 — HAProxy Gap Register

This register records the supplied repository/design evidence for Phase 1. It does not make live-environment claims, and no secrets are included. The register has mixed status: Phase 1 template/documentation items are implemented or documented, while VM2 coordination and live-environment blockers remain open.

## Gaps

### GAP-VM1-001 — Hard-coded HAProxy upstream address and ports

- **Description:** The original HAProxy configuration contained the literal `192.168.1.10:30080` and `192.168.1.10:30443`. Phase 1 replaces those literals with variables; the role checks nonempty host values, integer/range ports, and rendered syntax through Ansible `template.validate`. Host grammar, VM identity, DNS/reachability, VM2 acceptance, and application health remain UNKNOWN.
- **Evidence class:** GIT / UNKNOWN
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** RESOLVED_IN_PHASE1_TEMPLATE (live endpoint remains UNKNOWN)

### GAP-VM1-002 — PROXY-protocol and header chain is undefined

- **Description:** Phase 1 edge-contract defines that HAProxy does not inspect, inject, or strip headers and emits no PROXY protocol; the VM2/Traefik/Gateway end-to-end trust chain and client-IP provenance remain DEC.
- **Evidence class:** DEC
- **Severity:** BLOCKER
- **Owner:** JOINT
- **Resolution status:** OPEN

### GAP-VM1-003 — VM2 upstream, trust, and acceptance contract is missing

- **Description:** `edge-contract.md` captures the required VM2 inputs, but authoritative VM2 endpoint, trust, and acceptance values are absent.
- **Evidence class:** UNKNOWN
- **Severity:** BLOCKER
- **Owner:** JOINT
- **Resolution status:** OPEN

### GAP-VM1-004 — Idempotent infrastructure automation is absent

- **Description:** Phase 1 adds an idempotent Ansible role/playbook for installing, configuring, validating, and managing HAProxy on VM1 without managing network, firewall, NIC, SSH, Tailscale, or Kubernetes state.
- **Evidence class:** GIT
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** IMPLEMENTED_IN_PHASE1

### GAP-VM1-005 — Offline HAProxy syntax validation is absent

- **Description:** Phase 1 documents offline `haproxy -c` validation for a rendered configuration before deployment; the HAProxy binary and approved rendered VM2 values are unavailable in this workspace.
- **Evidence class:** GIT / UNKNOWN
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** DOCUMENTED_NOT_RUN (binary/rendered values unavailable)

### GAP-VM1-006 — CI gate for HAProxy infrastructure changes

- **Description:** `.github/workflows/ops1.yml` now runs the offline contract suite and `git diff --check` for VM1-owned changes. Rendered HAProxy and Ansible checks remain environment-dependent and are explicitly not claimed by CI.
- **Evidence class:** GIT
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** IMPLEMENTED_IN_PHASE1 (offline gate; runtime tools remain NOT_RUN)

### GAP-VM1-007 — Final tunnel timeout value and heartbeat contract are not approved

- **Description:** Phase 1 adds an explicit `timeout tunnel` to the HAProxy template with a default of `1h` for long-lived TCP tunnels; the final timeout and stream-heartbeat contract remain an SRE deployment decision.
- **Evidence class:** GIT / DEC
- **Severity:** HIGH
- **Owner:** VM1 / SRE
- **Resolution status:** IMPLEMENTED_IN_PHASE1_TEMPLATE (final SRE value DEC)

### GAP-VM1-008 — TCP health-check policy and live failure behavior remain unverified

- **Description:** The template includes `option tcp-check` and inter/fall/rise defaults, while live listener/readiness/failure behavior remains UNKNOWN.
- **Evidence class:** GIT
- **Severity:** HIGH
- **Owner:** JOINT
- **Resolution status:** IMPLEMENTED_IN_PHASE1_TEMPLATE (live health UNKNOWN)

### GAP-VM1-009 — Drain and graceful-stop policy is absent

- **Description:** There is no policy for connection draining, graceful HAProxy stop/reload, in-flight tunnel handling, or the maximum grace period during maintenance and failure recovery. Phase 1 Ansible role uses graceful reload (systemctl reload) after validated config change and hard-stop-after variable; final drain budget remains DEC.
- **Evidence class:** UNKNOWN
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** DOCUMENTED_IN_PHASE1 (live behavior UNKNOWN, final value DEC)

### GAP-VM1-010 — Network, netplan, and firewall state are not live-verified

- **Description:** Phase 1 now records the historical-versus-live boundary, proposed allow/deny matrix, placeholder-guarded firewall policy, and rescue requirements. No live NIC, route, Netplan, or firewall state is verified, and no apply path is provided.
- **Evidence class:** GIT
- **Severity:** HIGH
- **Owner:** VM1
- **Resolution status:** DOCUMENTED_PHASE1 (live state remains UNKNOWN)

### GAP-VM1-011 — Certificate lifecycle and ACME ownership are undocumented

- **Description:** No document assigns ownership for certificate issuance, ACME account and challenge handling, storage, renewal, HAProxy reload, expiry monitoring, or revocation.
- **Evidence class:** UNKNOWN
- **Severity:** HIGH
- **Owner:** JOINT
- **Resolution status:** OPEN

### GAP-VM1-012 — Request-matrix live execution is not run

- **Description:** A Phase 1 request matrix is documented in tests/request-matrix.md; all live scenarios are NOT_RUN/UNKNOWN until Phase 2 authorization.
- **Evidence class:** GIT
- **Severity:** HIGH
- **Owner:** JOINT
- **Resolution status:** IMPLEMENTED_IN_PHASE1 (all live scenarios NOT_RUN)

### GAP-VM1-013 — Gateway is not implemented

- **Description:** The gateway component required by the Phase 1 edge path has not been implemented, so the intended request-routing and acceptance path is incomplete.
- **Evidence class:** GIT
- **Severity:** BLOCKER
- **Owner:** JOINT
- **Resolution status:** OPEN

### GAP-VM1-014 — Argo development self-heal merge behavior is not bounded

- **Description:** Argo development self-heal could deploy Kubernetes manifest changes on merge. HAProxy itself is outside Argo, but the Kubernetes manifests are not, so deployment ownership, approval boundaries, and safeguards for this path are not defined.
- **Evidence class:** DEC
- **Severity:** HIGH
- **Owner:** JOINT
- **Resolution status:** OPEN

### GAP-VM1-015 — Traefik PROXY-protocol acceptance is not enabled

- **Description:** Current HAProxy emits neither PROXY directive, and Git Traefik does not evidence future acceptance.
- **Evidence class:** GIT
- **Severity:** BLOCKER
- **Owner:** VM2
- **Resolution status:** OPEN
