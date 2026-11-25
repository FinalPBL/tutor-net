# VM2–VM3 External Services Contract

**Status:** proposed contract; all endpoint identity, DNS, CIDR, TLS and runtime health
facts are `UNKNOWN`. `LIVE_VERIFIED=false`.

## Ownership

| Owner | Resources |
|---|---|
| VM1 | HAProxy, ingress, TLS and edge network |
| VM2 | K3s, Argo CD, Traefik, frontend/backend workloads and Spring Cloud API Gateway |
| VM3 | PostgreSQL, PgBouncer, Redis, Kafka, MinIO, persistent data, backups and host security |
| OPS-VM2 | Kubernetes Service/EndpointSlice/NetworkPolicy for application workloads and VM3 egress |
| OPS-VM3 | Host services, mounts, firewall, service accounts, TLS endpoints, backup/restore |

Argo CD must not deploy or reconcile VM3 stateful resources. VM2 must not run duplicate
production StatefulSets for these services. No source PVC/PV or current runtime is deleted
by this contract.

## Client interfaces

| Service | VM2 client interface | Port/status | Not permitted |
|---|---|---|---|
| PgBouncer | PostgreSQL wire protocol over TLS, private DNS, one database/role per service | TCP **TBD — REQUIRES VM VERIFICATION** | direct PostgreSQL from application pods; cross-service database access |
| PostgreSQL | pooler-to-database TLS and restricted management path | TCP **TBD — REQUIRES VM VERIFICATION** | public exposure or app credentials on management paths |
| Kafka | Kafka protocol over authenticated TLS, client bootstrap and every advertised broker reachable | TCP **TBD — REQUIRES VM VERIFICATION** | controller listener, host filesystem, unauthenticated public listener |
| Redis | authenticated TLS Redis protocol, Gateway-only private endpoint | TCP **TBD — REQUIRES VM VERIFICATION** | Profile cache/domain use without a separate ADR; public access |
| MinIO/S3 | HTTPS S3 API for service bucket/prefix | TCP **TBD — REQUIRES VM VERIFICATION** | console/admin endpoint to app workloads; public root credentials |
| Metrics/health | restricted monitoring route | port/path **TBD — REQUIRES VM VERIFICATION** | unrestricted public management endpoints |

The names `pgbouncer.vm3.<private-domain>`, `kafka.vm3.<private-domain>`,
`redis.vm3.<private-domain>`, and `s3.vm3.<private-domain>` are naming examples only;
`<private-domain>`, addresses, routes and certificate SANs remain `UNKNOWN`.
No historical address is an approved endpoint.

The GIT host firewall reference mentions TCP 5432 for both pooler and database;
the two services must have distinct bind-address/port tuples when colocated.
This is a source reference, not approval to bind either port. PostgreSQL's
backend endpoint is pooler/management-only. OPS3 must supply verified tuples;
OPS2 owns the corresponding application egress rules. No firewall file is changed here.

## Readiness and consumer handoff

| Dependency | Restricted readiness proof in Phase 2 | Startup and failure contract |
|---|---|---|
| PostgreSQL/PgBouncer | PostgreSQL readiness plus a TLS-authenticated per-service query through PgBouncer; role/grant and pool statistics review | Database ready before pooler; pooler process alone is not database readiness. Bound reconnect/backoff and test pool exhaustion without bypassing TLS or switching to direct DB access. |
| Redis | authenticated TLS PING and ACL denial tests, then Gateway limiter behavior | Gateway owner decides unavailable-Redis policy, TTL, key scope and command ACL. No approved algorithm/key schema yet; source starter dependency is not proof of an enabled consumer. |
| Kafka | authenticated broker API metadata, client authorization, advertised listener reachability | Local/test NewTopic beans do not provision production topics. Topic/ACL catalog precedes dependent producers/consumers. Verify bounded retries and offset recovery with service owners. |
| MinIO | selected-version health/readiness probes plus authorized bucket metadata, then designated object checksum test | Bucket/IAM readiness precedes service uploads. Do not grant root access to repair application bootstrap failures. |

OPS3 supplies verified endpoint identity, CA chain, allowed source networks,
service-specific account/policy references, readiness and maintenance status.
OPS2 supplies VM2 runtime configuration and Secret references; service owners
validate client compatibility and retry behavior. Credentials and connection
strings containing passwords never enter this document. TLS verification is
required on both PgBouncer client and PostgreSQL backend hops. Monitoring access
is a separately allowed source, not an implicit extension of application access.

Gateway acceptance must cover concurrent clients sharing one limiter, boundary
windows, expected 429 responses, restart/reset semantics and Redis unavailability.
OPS3 defines infrastructure access only; Gateway algorithm and storage schema
remain with the Gateway ADR and implementation owner.

## Security and operations contract

- VM2 source CIDRs are `UNKNOWN`; allow only the required VM2 application/monitoring
  sources after owner-approved firewall and NetworkPolicy evidence.
- TLS is required for non-local client traffic unless a separately approved trusted-link
  design proves otherwise. Certificate SANs, CA delivery and rotation are `UNKNOWN`.
- Authentication/authorization is per service: database role, Kafka ACL, Redis ACL, and
  MinIO access key/policy. Secrets are delivered by an approved secret mechanism and do
  not enter Git, logs, evidence, or endpoint strings.
- Health probes must be authenticated/restricted where appropriate and must distinguish
  process liveness from dependency readiness. Failure behavior is fail-closed for writes
  where data integrity requires it; retry budgets belong to the application owner.
- VM3 backups are off-host and encrypted. Backup age and restore proof are monitored;
  a backup file alone is not restore evidence.
- Argo CD's bundled control-plane Redis, if enabled on VM2, is a separate platform
  dependency: it is not the VM3 Gateway limiter, Profile cache, business storage, or an
  application endpoint, and must not be exposed to application workloads.
- Rotation changes are coordinated with VM2 without logging old or new secrets.

## Cutover boundary

This is a configuration contract, not a cutover authorization. Before Phase 2: verify
VM identities and routes, prove backup/restore, preserve the original source, migrate one
service at a time if required, compare database counts/constraints/sequences and object
checksums, test Kafka offsets/replay, then obtain a go/no-go approval. New writes make
rollback non-trivial; do not automatically reverse traffic after data divergence.
