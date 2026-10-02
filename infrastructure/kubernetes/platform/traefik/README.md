# Traefik

TutorNet ingress controller bootstrap configuration.

- Helm chart: `traefik/traefik`
- Chart version: `41.6.0`
- App version: `v3.7.13`
- Namespace: `ingress`
- Release: `traefik`

## Install / Upgrade

```bash
helm upgrade --install traefik traefik/traefik \
  --namespace ingress \
  --create-namespace \
  --version 41.6.0 \
  -f values.yaml
```

Traefik is a cluster platform dependency and is bootstrapped before TutorNet
application GitOps resources.
