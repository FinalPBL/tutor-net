# Argo CD Private Remote Access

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
