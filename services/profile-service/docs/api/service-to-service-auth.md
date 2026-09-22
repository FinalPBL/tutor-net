# Service-to-Service Authentication

## Decision

**Status: FOUNDATION_ONLY**

The template implements **inbound** JWT resource-server security. It does not implement a default outbound OAuth2 Client Credentials flow because issuer, registration, audience, scopes, and deployment topology are product/identity-provider decisions.

This is deliberate. A fake identity service or hard-coded audience would make the generic template less secure.

## Distinguish the Three Cases

| Case | Meaning | Correct approach |
|---|---|---|
| A. End-user delegated call | Service acts on behalf of a user | Propagate Bearer token only if contractual delegation semantics require it |
| B. Machine/service identity call | Service calls another service as itself | OAuth2 Client Credentials / workload identity, audience and scopes configured per environment |
| C. Async broker identity | Kafka event carries actor metadata | Preserve trusted event metadata; do not treat it as a live user bearer token |

**Never collapse all three into “just forward the JWT.”**

## Existing Extension Point

`platform/httpclient/RestClientConfiguration.java` builds the shared outbound `RestClient` and is the correct technical location for an optional authentication interceptor.

A service that has an approved identity-provider decision may add:
1. `spring-boot-starter-oauth2-client` dependency (if not already present)
2. `ClientRegistrationRepository` configuration from environment
3. `OAuth2AuthorizedClientManager`
4. A named/qualified `RestClient` interceptor that obtains a client-credentials token
5. Startup validation for required registration, audience, scopes
6. Tests proving token acquisition/propagation without logging token values

## Security Requirements for a Future Implementation
- Optional — no auth/local testing mode must be explicit and environment-restricted
- No client secret, access token, or refresh token in logs
- No hard-coded service names/audiences/scopes
- Validate missing/invalid config at startup
- Separate delegated-token interceptor from machine-token interceptor
- Do not implement token exchange without an actual authorization-server requirement
- Do not implement mTLS in application source; it is a deployment/service-mesh concern

## Related Source
- `platform/security/SecurityConfiguration.java` (inbound resource server)
- `platform/security/CurrentActorProvider.java`
- `platform/httpclient/RestClientConfiguration.java` (outbound extension point)

## Canonical References
- RFC 6749 (OAuth 2.0 Authorization Framework)
- RFC 6750 (Bearer Token Usage)
- Spring Security OAuth2 Client official documentation
