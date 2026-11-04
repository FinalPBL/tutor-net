# Argo CD

TutorNet GitOps controller bootstrap configuration.

- Helm chart: `argo/argo-cd`
- Chart version: `10.9.4`
- App version: `v3.5.3`
- Namespace: `argocd`
- Release: `argo-cd`

## Install / Upgrade

```bash
helm upgrade --install argo-cd argo/argo-cd \
  --namespace argocd \
  --create-namespace \
  --version 10.9.4 \
  -f values.yaml
```

Argo CD is bootstrap infrastructure.

Application resources managed by Argo CD are stored separately under
`infrastructure/kubernetes`.
