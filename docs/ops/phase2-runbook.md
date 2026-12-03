# OPS2 Phase 2 — NOT RUN / explicit approval required

Phase 1 changes source only. No SSH, live kubectl, installer, Helm install,
Argo synchronization, reboot, firewall mutation, cutover or production-secret
operation was authorized. Use an owner-approved PowerShell/SSH runner later;
its path, operator identity and host-key fingerprints are INPUT_REQUIRED.
Never disable SSH host-key verification. Do not log kubeconfig, server token,
Secret.data, OAuth material, credentials or private peer inventory.

## Access and host preflight

1. Approve exact commit and scanned immutable Gateway image digest, deployment
   target, maintenance window, operator/sudo permissions and rollback owner.
   Confirm Tailnet SSH, correct VM2 host key/VMware identity and console rescue.
2. Through the approved runner record OS/kernel/architecture, hostname, NIC/MAC,
   private IPs, routes, DNS/NTP, CPU/RAM, filesystem free space/inodes and storage
   mount identity. Historical IPs are evidence only. Host-only has no assumed
   default gateway; preserve NAT outbound and Tailscale management.
3. Confirm Linux cgroups, overlay/br_netfilter, IP forwarding, DNS and required
   K3s ports/source restrictions against the selected K3s requirements. Discover
   Pod/Service CIDRs; never substitute the historical 10.42.0.0/24 typo. Preserve
   the K3s NetworkPolicy controller and DNS/local-path provisioner. Confirm CNI
   actually enforces policies; a rendered NetworkPolicy is not enforcement proof.
4. Record installed K3s version and choose an exact `vX.Y.Z+k3sN` release only
   after Kubernetes/Traefik/Argo/Tailscale compatibility review. No version is
   selected from `latest` or a floating install channel. Download the official
   artifact/installer from that release and verify publisher checksums. Existing
   installations require a reviewed upgrade plan, never a reinstall shortcut.

## K3s datastore and installation contract

Discover SQLite/embedded etcd/external datastore and all current config sources
(systemd, config.yaml and config.yaml.d) without dumping secret values. Back up
datastore, matching server token and configuration off-host under encryption;
prove a restore with the selected version before restart/IP rebind. SQLite
requires a consistent database backup procedure; embedded etcd uses K3s
snapshots; an external datastore requires its owner-supported backup. Protect
the server token as part of restoration, not just the database file.

The reviewed K3s config must explicitly supply verified node-ip/advertise
address/TLS SAN and non-overlapping Pod/Service CIDRs, kubeconfig mode 0600 and
owner-approved datastore options. Disable bundled Traefik/ServiceLB **only as
part of the approved ownership transition** to the existing standalone Traefik
NodePort release. Do not disable local-storage, DNS, metrics or policy control
by assumption. Never rewrite node IP/TLS SAN using a search-and-replace of old
IP text. Inventory legacy resources and ownership before any change.

## Platform and storage readiness

- Check nodes Ready, scheduling/taints, control-plane backup age/restore proof,
  DNS, CNI, StorageClass and quotas; plan actual capacity for application limits,
  Gateway surge and H3. Confirm at least 75Gi free against H3's 54Gi requests.
- Preserve H3's five local-path PVCs and separately approved Argo control-plane
  Redis. Neither exception permits VM3 business data workloads on VM2. Do not
  delete any legacy business PV/PVC/StatefulSet; use the separate cleanup plan.
- Inspect live root/ApplicationSet policies before syncing. Source root currently
  automates prune/self-heal and uses default project. New OPS2 Applications are
  outside that root, manual-sync, and have no prune/finalizer. Review root changes
  separately. Keep all six H3 children manual; never sync all as a shortcut.
- Pin/review Traefik 41.6.0 and Argo 10.9.4 chart values against the actual K3s
  version. Avoid a duplicate K3s Traefik. Restrict NodePorts to VM1. Decide TLS
  termination, re-encryption, redirect/certificate ownership and proxy chain with
  OPS1; the historical TCP passthrough config is not an approved new TLS contract.

## Tailscale/H3 prerequisite

Review chart 1.104.4 CRDs and cluster RBAC, precreate `operator-oauth` out of band,
approve tag ownership/grants, MagicDNS and HTTPS. Keep Kubernetes API proxy off.
Use one Argo owner for the Operator; no parallel Helm ownership. Verify
`ProxyGroup` v1alpha1 and `tailscale` IngressClass exist and the H3 Grafana
ProxyGroup can be admitted. Only then manually sync H3 config/workload children
in H3's documented order. Prove Grafana authorized Tailnet access and denied
unauthorized/public access. No Funnel or public Grafana Ingress is allowed.

## Gateway activation and VM3 tests

1. Fill a non-secret copy of `phase2-inputs.example.json`; run
   `python infrastructure/kubernetes/ops2/preflight.py <owner-inputs.json>`.
   This checks input shape only; signed owner evidence is still required. Never
   put credentials into that input file or Git. Do not deploy `local-test` profile.
2. OPS3 supplies actual Redis private TLS endpoint, CA/SAN, ACL and restricted
   sources. Prove authenticated PING, Lua command permissions, denied unrelated
   keys, persistence/reset/eviction policy and bounded outage behavior. Other
   service owners test PgBouncer queries, Kafka metadata/ACLs and S3 checksums;
   do not claim these based on TCP connect alone or bypass PgBouncer.
3. Identity owner approves issuer/JWKS/audience/RS256/scopes, timestamp skew,
   JWKS rotation/outage behavior. Frontend owner approves exact CORS origins.
   Review only implemented service routes, methods, scopes, relay and quotas.
   Keep Identity/admin/internal/stream routes disabled without separate contracts.
4. Replace non-release image input with scanned published digest; configure
   Secret refs/CA, approved routes, origins and narrow Redis/JWKS/backend egress.
   Create reviewed Profile ingress policy from the Gateway. **Existing staging
   all-pod/internal and direct-Traefik allow rules are additive**: replace/narrow
   those legacy allowances before public activation; adding a deny policy cannot
   close them. Test direct backend ingress denied from Traefik/untrusted pods.
   This is an activation blocker, not a claimed source-policy override.
5. Configure the host-specific TLS Ingress from the excluded example. Do not
   expose actuator/metrics/debug routes. Set replicas to two after capacity
   review. Manually sync the restricted Gateway AppProject/Application, then
   rollout. Argo owns resources; no simultaneous kubectl apply or Helm upgrade.
6. Verify probes/rollout, JWT allow/deny/expiry/scopes, CORS preflight, spoofed
   headers, authenticated uploads/size limits, simultaneous requests across both
   replicas, 429/Retry-After and Redis outage 503. Restore Redis and verify
   recovery. Validate sanitized logs and actual W3C trace continuity end to end.
7. H3 must approve collector ingress and OTLP transport/endpoint before enabling
   export. Prove emitted trace/log/metric ingestion and no sensitive fields;
   Pod readiness is not telemetry evidence. Public streams remain disabled.

## End-user acceptance and rollback

Test Client → VM1 HAProxy → VM2 Traefik → Java Gateway → implemented backend →
authorized VM3 dependency with real data and trace/request/correlation evidence.
Record exact SHA/digest, runner, redacted timestamps and successful/denied
requests. Halt on unexpected 5xx, unready workloads, data inconsistency, broken
Tailnet management or abuse bypass. No production success is inferred from stubs.

Rollback via reviewed GitOps: disable affected route/Ingress, drain traffic and
restore previous digest/config manually. Retain H3 PVCs, datastore backups,
certificates, VM3 data and Redis state. Never turn on prune to simplify rollback.
No automated reverse cutover after divergent writes. Host/network/datastore
changes require their own tested rescue/restore plan and signoff.

Sources: [K3s requirements](https://docs.k3s.io/installation/requirements),
[K3s configuration](https://docs.k3s.io/installation/configuration),
[K3s backup/restore](https://docs.k3s.io/datastore/backup-restore),
[Tailscale install](https://tailscale.com/docs/kubernetes-operator/install-operator),
[Tailnet Ingress](https://tailscale.com/docs/kubernetes-operator/ingress).
