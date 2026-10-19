# TutorNet Host Network Plan

TutorNet currently runs on a single Ubuntu VMware guest.

## Current management/uplink

- Interface: ens33
- Address: 192.168.1.10/24
- Purpose:
  - SSH
  - Tailscale
  - current K3s node address
  - temporary management/uplink

This interface must not be modified during remote-only administration.

## Target zones

| Zone | Subnet | Host IP | Purpose |
|---|---|---|---|
| Public | 10.20.0.0/24 | 10.20.0.10 | HAProxy / edge |
| App | 10.20.10.0/24 | 10.20.10.10 | K3s / Traefik / applications |
| Data | 10.20.20.0/24 | 10.20.20.10 | PostgreSQL / PgBouncer |
| Management | 192.168.1.0/24 | 192.168.1.10 | SSH / Tailscale / administration |

## VMware requirement

The existing VM remains a single VM.

Three additional VMware virtual NICs must later be attached:

- VMnet2 -> Public
- VMnet3 -> App
- VMnet4 -> Data

Do not migrate K3s or HAProxy until all three NICs are visible inside Ubuntu.

## Safety

Do not modify:

- ens33
- K3s node-ip
- K3s advertise-address
- K3s flannel-iface

while administration is only available through the current SSH connection.
