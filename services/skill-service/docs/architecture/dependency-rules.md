# Dependency Rules

These rules are **machine-enforced** by `src/test/java/com/company/microservice/CleanArchitectureTest.java`.

## Rule 1: Domain Is Framework Independent

### RULE
Classes in `..domain..` must not depend on Spring, Jakarta, application, adapter, infrastructure, or platform packages.

### WHY
Domain rules must be testable without a running framework and must not be coupled to delivery mechanisms or persistence technology.

### BAD SHAPE
```
DomainEntity → @Entity / JpaRepository / KafkaTemplate / RestClient
```

### CORRECT SHAPE
```
DomainEntity → pure Java values and domain rules
ApplicationUseCase → calls outbound port
PersistenceAdapter → uses JPA
```

### EXCEPTION
None. If a type requires framework integration, it is not a domain type.

### HOW ENFORCED
ArchUnit: `CleanArchitectureTest.domainIsFrameworkIndependent()`

---

## Rule 2: Application Does Not Depend on Outer Layers

### RULE
Classes in `..application..` must not depend on adapters, infrastructure, platform, Spring Web/Data/Security, JPA, or Servlet APIs.

### WHY
Application use cases need stable contracts, not technical implementations. This supports isolated unit tests and technology replacement.

### BAD SHAPE
```
ApplicationUseCase → JpaRepository
ApplicationUseCase → KafkaTemplate
ApplicationUseCase → RestClient
```

### CORRECT SHAPE
```
ApplicationUseCase → OutboundPort interface
PersistenceAdapter → implements OutboundPort → JpaRepository
KafkaAdapter → implements OutboundPort → KafkaEventPublisher
```

### EXCEPTION
Spring's `@Transactional` can be used only if explicitly decided and tested; prefer transaction demarcation in application use case services, not controllers.

### HOW ENFORCED
ArchUnit: `CleanArchitectureTest.applicationDoesNotDependOnOuterLayers()`

---

## Rule 3: Inbound and Outbound Adapters Are Isolated

### RULE
`adapter.in` must not depend on `adapter.out`, and `adapter.out` must not depend on `adapter.in`.

### WHY
An HTTP controller should call an application port, not a persistence implementation. Otherwise changing delivery/persistence technology spreads through the codebase.

### BAD SHAPE
```
Controller → JpaRepository
KafkaConsumer → HttpAdapter
```

### CORRECT SHAPE
```
Controller → InboundPort → UseCase → OutboundPort → PersistenceAdapter → JpaRepository
```

### EXCEPTION
None. Introduce an application port if communication is required.

### HOW ENFORCED
ArchUnit: `inboundAdaptersDoNotReachIntoOutboundAdapters()` and `outboundAdaptersDoNotDependOnInboundAdapters()`

---

## Rule 4: Controllers Live in the Inbound Web Adapter

### RULE
Any class ending in `Controller` must reside under `adapter.in.web`.

### WHY
HTTP delivery is an inbound adapter responsibility. Placing controllers in platform/application hides transport coupling.

### HOW ENFORCED
ArchUnit: `controllersLiveInInboundWebAdapter()`

---

## Rule 5: Use Cases Live in Application Use Case Package

### RULE
Any class ending in `UseCase` must reside under `application.usecase`.

### WHY
A predictable place makes business orchestration discoverable and preserves dependency direction.

### HOW ENFORCED
ArchUnit: `useCasesLiveInApplicationUsecasePackage()`

## CQRS Clarification

When a future service-specific CQRS application is justified, command and query inbound ports/use cases remain in `application` and use outbound ports; adapters remain isolated. Do not add `ReadDatabase`, `WriteDatabase`, `ReadDataSource`, `WriteDataSource`, a command/query bus, or cross-service database access without the explicit architecture decision required by [`cqrs.md`](cqrs.md).

---

## Future Stable Rules

When adding non-placeholder services, consider adding stable rules for:
- `adapter.out.persistence` implements only application outbound ports
- Platform has no business package dependencies
- No `JpaRepository` appears outside persistence adapters
- No `KafkaTemplate` appears outside messaging adapters/platform infrastructure

Do not enforce incidental package layouts that make harmless refactoring brittle.
