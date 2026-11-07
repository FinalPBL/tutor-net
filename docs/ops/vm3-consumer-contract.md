# OPS2 consumers of VM3

Source authority: [merged OPS3 contract](../operations/vm3/external-services-contract.md).
`LIVE_VERIFIED=false`. OPS3's merge supplied validation contracts, not endpoints
or running services. No selectorless Service/EndpointSlice is generated with
unverified addresses. Applications use owner-approved private DNS; if a bridge
is later needed OPS2 owns it only after endpoint identity verification.

| Consumer | Transport and identity | Configuration handoff |
|---|---|---|
| Gateway limiter | Redis authenticated TLS; private VM3 host/port INPUT_REQUIRED | `api-gateway-runtime`: redis-host, redis-port, redis-username, redis-password; CA through approved JVM trust mechanism; limiter-hmac-key supplied separately |
| Business service | PostgreSQL TLS through PgBouncer only; per-service role/database | Service owner config/Secret refs after OPS3 provides distinct pooler/backend bind tuples; Gateway has no DB |
| Approved event consumer | Kafka SASL/TLS or approved mutually authenticated TLS; bootstrap and every advertised broker | Service-owned topic/ACL/client contract; no Gateway Kafka capability |
| Approved upload service | HTTPS S3 API; bucket/prefix scoped access key, never root/console | Service-owned endpoint/region/bucket and Secret refs; no Gateway MinIO client |

Ports, private names, source CIDRs, CA/SAN, credential values, versions, capacity
and readiness are INPUT_REQUIRED. No historical host/port is live truth. Enable
no cache, database, Kafka or object-store capability on another service here.

Redis ACL is restricted to `~rl:v1:*` and the commands required by the script:
TIME, ZREMRANGEBYSCORE, ZCARD, ZADD, PEXPIRE, ZRANGE, EVAL/EVALSHA and SCRIPT LOAD,
plus required authenticated connection negotiation and PING. Verify exact
Lettuce HELLO/CLIENT/SELECT behavior and deny unrelated keys/commands in Phase 2.
Do not grant FLUSHALL/FLUSHDB or broad business key access. Allow script execution
only to this account with network isolation. Redis version must support TIME in
the script and effects replication; fixture version is 7.4.2, not a VM3 pin.

The owner approves disposable limiter state, non-evicting operational capacity
or isolation, HMAC rotation, server clock discipline and the restart quota-reset
implication. Normal client clock skew cannot affect Lua enforcement; backwards
Redis clock steps conservatively retain entries and require an operations alert.
No public fail-open exception is implemented. On timeout/auth/script failure the
Gateway returns bounded 503, not 429, without retrying/double-consuming quota.

OPS2 egress remains denied until verified destination CIDR/port rules and matching
VM3 firewall restrictions exist. TLS verifies hostname and CA; never trust-all.
H3 collector ingress/export is separate and needs H3 owner approval. Nothing in
this contract proves inter-VM connectivity or modifies OPS3/H3 source.
