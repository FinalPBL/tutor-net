# TutorNet Firewall Matrix

## Allowed

Management -> Host
- SSH 22
- Kubernetes API 6443
- administrative access

Public -> App
- HTTP/HTTPS traffic required for HAProxy -> Traefik

App -> Data
- TCP 5432 to PgBouncer

PgBouncer -> PostgreSQL
- TCP 5432

## Denied

Public -> Data
Internet -> Data
Internet -> Kubernetes API
Public -> PostgreSQL
Application workloads -> PostgreSQL directly
