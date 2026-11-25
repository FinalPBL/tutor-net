# TutorNet Host Network Plan — Historical / Phase 1 Contract

**Status: `PHASE1_BLOCKED` — no live addresses, interfaces, routes, or VMware
network identifiers are verified by this repository.**

This file preserves the older single-VM design as historical reference. It is
not an activation manifest. VM1 is now the HAProxy edge, VM2 owns K3s/Traefik/
stateless workloads, and VM3 owns PostgreSQL/PgBouncer, Redis, Kafka, and MinIO.
The values below must not be copied into a live host configuration without an
owner-supplied inventory and a separately approved Phase 2 change.

## Historical example (not live evidence)

## Current management/uplink

- Interface: ens33
- Address: 192.168.1.10/24
- Purpose:
  - SSH
  - Tailscale
  - current K3s node address
  - temporary management/uplink

This interface must not be modified during remote-only administration.

## Proposed zones (inputs required; not live facts)

| Zone | Subnet | Host IP | Purpose |
|---|---|---|---|
| Public | 10.20.0.0/24 | 10.20.0.10 | HAProxy / edge |
| App | 10.20.10.0/24 | 10.20.10.10 | K3s / Traefik / applications |
| Data | 10.20.20.0/24 | 10.20.20.10 | PostgreSQL / PgBouncer |
| Management | 192.168.1.0/24 | 192.168.1.10 | SSH / Tailscale / administration |

## VMware / host prerequisites

The existing VM remains a single VM.

Three additional VMware virtual NICs must later be attached:

- VMnet2 -> Public
- VMnet3 -> App
- VMnet4 -> Data

Do not migrate K3s or HAProxy until the owner verifies each NIC by MAC,
interface name, link state, address, route, and VMware attachment.

## Ownership and routing contract

- VM1 owns public HTTP/HTTPS ingress and HAProxy only.
- VM2 accepts only the approved VM1 source range on the Traefik listener and
  owns TLS termination, SNI, redirect, and HTTP forwarded-header decisions.
- VM3 is private data infrastructure; it is never a public HAProxy backend.
- SSH and Tailscale administration are separate from public ingress.
- Host-only/private links have no default gateway unless the approved inventory
  proves otherwise; outbound DNS/NTP/update access must use the approved uplink.
- Firewall changes are represented by the non-deployable policy in
  `FIREWALL-MATRIX.md` and `firewall-policy.example.yml`; no apply is permitted
  in Phase 1.

## Safety and rescue

Do not modify:

- ens33
- K3s node-ip
- K3s advertise-address
- K3s flannel-iface

while administration is only available through the current SSH connection.

Before any future network or firewall change, verify an independent VMware
console or other approved rescue path, capture the current routes and firewall
state, use a reversible trial mechanism, and stop if management access or the
health baseline changes.
