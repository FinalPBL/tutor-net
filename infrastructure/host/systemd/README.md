# Host systemd ownership notes

## Argo CD private remote access (historical reference)

Argo CD is exposed only through Tailscale.

```text
https://microservice.taila41b15.ts.net:8443
        |
        v
Tailscale Serve
        |
        v
127.0.0.1:8081
        |
        v
kubectl port-forward
        |
        v
Argo CD Service
```

## Install systemd service

```bash
sudo cp infrastructure/host/systemd/argocd-tailscale.service /etc/systemd/system/argocd-tailscale.service
sudo systemctl daemon-reload
sudo systemctl enable --now argocd-tailscale.service
```

## Configure Tailscale Serve

```bash
sudo tailscale serve --https=8443 --bg 8081
```

## Verify

```bash
systemctl is-enabled argocd-tailscale.service
systemctl is-active argocd-tailscale.service
sudo tailscale serve status
```

Argo CD URL:

```text
https://microservice.taila41b15.ts.net:8443
```

This endpoint is tailnet-only.

Do not expose Argo CD using Tailscale Funnel.

The `argocd-tailscale.service` example belongs to the historical single-host
arrangement. It is not an OPS1 VM1 HAProxy deployment contract and must not be
installed, moved, or reassigned to VM1 by this Phase 1 change. Argo CD remains
private management access owned by the VM2/platform operator.

## HAProxy ownership

HAProxy is a separate VM1 host service managed by the OPS1 Ansible role under
`infrastructure/host/haproxy/ansible/`. Its validation, backup, graceful reload,
logs, and rollback contract are documented there and in the VM1 Phase 2 handoff.
