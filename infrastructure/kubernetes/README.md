# infrastructure/kubernetes/

Kubernetes manifests for TutorNET production deployment.

## Purpose

This directory holds Kubernetes resources for deploying TutorNET services
and supporting infrastructure.

## Service Discovery

Use **Kubernetes Service DNS** for service-to-service communication.

Do not introduce Eureka, Consul, or a service registry without a justified ADR.
Kubernetes provides service discovery natively via DNS.

## Structure (when populated)

```
kubernetes/
├── namespaces/
├── services/
│   └── <service-name>/
│       ├── deployment.yaml
│       ├── service.yaml
│       ├── configmap.yaml
│       └── hpa.yaml
├── gateway/
│   └── ingress.yaml
└── rbac/
```

## Security Rules

- Never commit actual secrets to this directory
- Use Kubernetes Secrets references or a secrets manager (Vault, AWS Secrets Manager)
- Apply least-privilege RBAC to all service accounts

## Current State

No Kubernetes manifests have been created yet.
Populate this directory when the first service is ready for production deployment.
