# Package Structure

## Established Convention

Do not invent a new package convention when the existing one is correct.

```
com.company.microservice
├── MicroserviceTemplateApplication.java
├── domain/
├── application/
│   ├── port/in/
│   ├── port/out/
│   └── usecase/
├── adapter/
│   ├── in/web/
│   ├── in/messaging/
│   ├── in/websocket/
│   └── out/
│       ├── persistence/
│       ├── http/
│       ├── messaging/
│       └── cache/
├── platform/
│   ├── async/
│   ├── cache/
│   ├── clientlog/
│   ├── configuration/
│   ├── context/
│   ├── httpclient/
│   ├── id/
│   ├── idempotency/
│   ├── logging/
│   ├── messaging/
│   ├── persistence/
│   │   ├── inbox/
│   │   └── outbox/
│   ├── resilience/
│   ├── scheduling/
│   ├── security/
│   └── web/
└── infrastructure/
```

## Why `platform` Exists

`platform` contains cross-cutting, technical, reusable primitives such as:
- `IdGenerator`
- `Clock` configuration
- `RequestContext`
- ProblemDetail error handling
- Security configuration
- RestClient configuration
- Kafka envelope/publisher
- Outbox/Inbox infrastructure
- Idempotency handling

It does NOT contain business use cases, aggregates, services, or TutorNET terms.

## New Service Package Example

For a hypothetical `catalog` service, do NOT create `platform/catalog`. Create:

```
domain/catalog/
application/usecase/catalog/
application/port/in/catalog/
application/port/out/catalog/
adapter/in/web/catalog/
adapter/out/persistence/catalog/
```

The exact feature subpackage can be chosen per service, but preserve top-level layer boundaries.

## Package-Level Documentation

Existing `package-info.java` files describe the intent of placeholder layers. Keep them accurate when material code is added.
