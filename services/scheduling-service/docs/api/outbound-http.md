# Outbound HTTP

## Existing Capability

Use the singleton `RestClient` bean named `platformRestClient`, configured by:
- `platform/httpclient/RestClientConfiguration.java`
- `platform/configuration/HttpClientProperties.java`

## RULE
Outbound HTTP integration code belongs in `adapter.out.http` and implements an application outbound port.

## WHY
Application code depends on an intent-level contract, not on Spring `RestClient` or a vendor API.

## Correct Shape
```
Application Use Case → ProductCatalogPort
ProductCatalogHttpAdapter (adapter.out.http) → platformRestClient → external service
```

## Provided Behavior
- Connect timeout: `platform.http-client.connect-timeout` (default 2s)
- Read timeout: `platform.http-client.read-timeout` (default 5s)
- Automatic `X-Request-Id` and `X-Correlation-Id` propagation from `RequestContextHolder`
- Non-success HTTP statuses map to `RemoteServiceException`, carrying status and parsed ProblemDetail when provided

## Retry / Circuit Breaker
Do not retry blindly. Evaluate:
1. Is the operation safe to retry?
2. Is the remote operation idempotent?
3. Would retry amplify load during outage?
4. Is a circuit breaker justified?

Use `CircuitBreakerExecutor` only for genuinely failure-prone external dependencies.

## Authentication
See `service-to-service-auth.md`. Do not automatically forward an end-user JWT for machine identity calls.

## Tests
`RestClientConfigurationTest` verifies request-context headers, timeouts, and remote ProblemDetail mapping.
