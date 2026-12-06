# Internal gRPC server security

The Skill validation RPC is disabled by default. Enable it only with
`GRPC_SERVER_ENABLED=true` and inject all TLS material through deployment
secrets or mounted files:

- `GRPC_TLS_CERTIFICATE_CHAIN`: server certificate chain file
- `GRPC_TLS_PRIVATE_KEY`: server private key file
- `GRPC_TLS_TRUST_CERTIFICATE_COLLECTION`: trusted internal CA bundle
- `GRPC_ALLOWED_CLIENT_IDENTITY`: exact URI SAN, normally
  `spiffe://tutornet/marketplace-service`
- `GRPC_SERVER_PORT`: private listener port (default `9090`)

The listener requires TLS client authentication, accepts TLS 1.3 (with TLS 1.2
for compatibility), and rejects calls unless the peer certificate contains the
configured URI SAN. Request metadata, user JWTs, and caller-provided service
names are never used as machine identity. Missing or invalid enabled-listener
configuration fails startup closed. The listener is not routed through the
public gateway.

The validation RPC checks for cancellation before and between catalog lookups.
When a checkpoint observes a caller cancellation or an expired RPC deadline,
the adapter uses `CANCELLED` or `DEADLINE_EXCEEDED`, respectively.

Certificates, private keys, CA bundles, and generated Java sources must not be
committed. The production CA/SPIFFE issuer and rotation mechanism remain the
operational decisions recorded as unresolved in ADR 0005.
