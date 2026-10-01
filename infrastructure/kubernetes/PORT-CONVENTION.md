# TutorNET Kubernetes Port Convention

## Purpose

This document defines the network port convention for TutorNET microservices.

The goal is to keep Kubernetes service networking predictable and make the
deployment of multiple microservices easy to audit.

## 1. Microservice container port

All TutorNET HTTP microservices should expose their application HTTP server
on container port `8080` unless a service has a documented exception.

Example:

```yaml
ports:
  - name: http
    containerPort: 8080
```

The application runtime port and the Kubernetes container port should normally
remain aligned.

## 2. Kubernetes Service port

The Kubernetes Service for an HTTP microservice should use:

```text
port:       8080
targetPort: 8080
```

Example:

```yaml
ports:
  - name: http
    port: 8080
    targetPort: 8080
```

Kubernetes Service names provide service-level identity and discovery.
Microservices therefore do not need unique ports merely because they run in
the same Kubernetes cluster.

For example:

```text
profile-service:8080
skill-service:8080
identity-service:8080
```

These services can all use port `8080`.

## 3. Local development ports

Local development ports may be different from the container port because
multiple services may need to run simultaneously on the same developer
machine.

The host port must therefore be unique when multiple services are exposed
directly to the host.

Current Profile Service configuration:

```text
Local host port: 8083
Container port: 8080
```

This distinction is intentional.

A future service may use another local host port while still using container
port `8080`.

Example:

```text
profile-service  -> localhost:8083 -> container:8080
skill-service    -> localhost:8084 -> container:8080
identity-service -> localhost:8085 -> container:8080
```

The local port allocation is a development concern and must not be used as
the Kubernetes service port convention.

## 4. Integration tests

Integration tests may use dynamically allocated ports.

For example, Spring Boot integration tests may access:

```text
local.server.port
```

Such dynamically allocated test ports are test-runtime details and are not
part of the Kubernetes network contract.

## 5. External access

Business microservices should not receive individual public ports merely to
make them externally reachable.

The intended external traffic model is:

```text
Client
  |
  v
Gateway / Ingress
  |
  +--> profile-service:8080
  |
  +--> skill-service:8080
  |
  +--> identity-service:8080
  |
  +--> ...
```

The external HTTP/HTTPS entry point is responsible for routing traffic to
internal Kubernetes Services.

Individual microservices should therefore not require a unique NodePort.

## 6. Infrastructure ports

Infrastructure components retain their technology-specific ports.

Examples:

```text
PostgreSQL : 5432
Redis      : 6379
Kafka      : 9092
MinIO      : 9000 / 9001
```

Infrastructure ports must not be confused with the HTTP microservice
convention.

## 7. Audit rule

When reviewing a TutorNET microservice deployment, the expected HTTP path is:

```text
Container
    |
    | 8080
    v
Kubernetes Service
    |
    | 8080
    v
Internal service discovery
```

A reviewer should normally expect:

```yaml
containerPort: 8080
```

and:

```yaml
port: 8080
targetPort: 8080
```

A different application/container port requires a documented reason.

## 8. Current Profile Service

The current Profile Service establishes the first concrete implementation
of this convention:

```text
Local development : 8083
Container         : 8080
Kubernetes        : 8080
```

This service therefore does not need a port change before Kubernetes
deployment.

## 9. Future services

The project currently contains the Profile Service on this branch.

Additional microservices should follow this convention when they are added.

The convention does not require assigning Kubernetes ports such as:

```text
8081
8082
8083
...
```

to different services.

Service identity is provided by the Kubernetes Service name, namespace,
and DNS rather than by assigning a unique HTTP port to every microservice.
