# Identity REST contract snapshots

- [v2](identity-service-v2.yaml): email-first registration. Canonical authoring source:
  [service OpenAPI](../../../services/identity-service/docs/identity/openapi.yaml).
  Keep the v2 snapshot byte-identical when editing the service source.
- [v1](identity-service-v1.yaml): historical consumer migration reference only.
  The vulnerable token-only verification behavior is retired, not supported in parallel.

See [ADR 0006](../../../docs/adr/0006-identity-email-first-registration.md) and
[client/cutover guide](../../../services/identity-service/docs/identity/email-first-registration.md).
Both versions document logout using a refresh token and a 204 response.
These files are repository contracts, not a deployment or external publication.
