# Security Baseline

- Default `platform.security.mode` is `DENY_ALL`.
- `JWT` mode is an inbound OAuth2 resource-server foundation. It requires
  `platform.security.jwt-jwk-set-uri`, `platform.security.jwt-issuer-uri` and
  `platform.security.jwt-audience` (env `IDENTITY_JWKS_URI`, `IDENTITY_ISSUER`, `IDENTITY_AUDIENCE`),
  verifies RS256 tokens from Identity's JWKS, maps the `roles` claim to `ROLE_*` authorities, and
  derives the caller through `CurrentActorProvider`.
- `PERMIT_ALL` is restricted by startup validation to `local`/`test` profiles.
- Outbound OAuth2 Client Credentials remains **FOUNDATION_ONLY** until a real IdP registration,
  audience, scopes, and deployment requirements exist. See
  [`../api/service-to-service-auth.md`](../api/service-to-service-auth.md).
- RFC 9457 errors come from `ApiProblemFactory` and security entry/access-denied handlers.
- Do not place credentials, access tokens, refresh tokens, or client secrets in source, logs, docs,
  migrations, or test fixtures.
- Trust proxy forwarding at deployment/server configuration. Raw `X-Forwarded-For` is not a caller
  identity and application code must not use it as one.

GitHub workflows use least-privilege job permissions and immutable action pins. Refresh pins only
through reviewed updates.
