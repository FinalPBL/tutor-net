# HAProxy

HAProxy is the host-level edge proxy in the current single-server TutorNet lab.

## Traffic Flow

```text
Internet / LAN
      |
      v
HAProxy :80 / :443
      |
      v
Traefik NodePort
:30080 / :30443
      |
      v
Kubernetes Ingress
      |
      v
TutorNet workloads
```

## Install

```bash
sudo apt update
sudo apt install -y haproxy
```

## Deploy Configuration

Validate the configuration first:

```bash
sudo haproxy -c -f haproxy.cfg
```

Copy it to the host:

```bash
sudo cp haproxy.cfg /etc/haproxy/haproxy.cfg
```

Restart and enable HAProxy:

```bash
sudo systemctl restart haproxy
sudo systemctl enable haproxy
```

Verify:

```bash
sudo systemctl status haproxy --no-pager
sudo ss -lntp | grep -E ':(80|443)\b'
```

## Architecture Role

HAProxy is outside Kubernetes and acts as the edge entry point.

Current traffic path:

```text
Client
  |
  v
HAProxy
  |
  +--> :80  -> Traefik :30080
  |
  +--> :443 -> Traefik :30443
```

TLS termination and Kubernetes ingress routing remain handled by Traefik.

## GitOps Boundary

HAProxy is host-level infrastructure and is not reconciled by Argo CD.

The configuration stored here is the desired host configuration and should be
reviewed through Git before being copied to `/etc/haproxy/haproxy.cfg`.
