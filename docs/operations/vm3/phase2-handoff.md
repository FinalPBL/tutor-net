# VM3 Phase 2 operator handoff

Phase 2 is not authorized by Phase 1. All live checks below are NOT RUN.
Use the reviewed Phase 1 SHA, not an uncommitted workspace, for any later handoff.

## Approval and stop conditions

The owner must provide an approval ID, maintenance window, target hostname and
pinned SSH host key, approved least-privilege runner, console recovery path,
current runtime inventory and chosen single runtime owner. Require verified
persistent mount UUID/device/capacity evidence, version/artifact pins, network
and TLS identities, secret delivery and rotation, off-host backup destination,
retention, RPO/RTO, encryption key custody and an isolated restore rehearsal.
Each unknown is a stop condition for the affected service, not permission to
use a historical value. No automated deployment entrypoint exists in this package.

If a working Compose or other runtime exists, preserve it and compare it with
the proposed systemd owner before approving migration. Do not start a duplicate
runtime or let Argo prune the source. H3 telemetry PVCs remain on VM2.

## Ordered operator checks

| Stage | Required evidence and go/no-go |
|---|---|
| Host/network | Match approved host identity/key; inspect OS, service manager, time, routes, DNS, firewall, existing listeners and runtime owner. Verify VM2 source addresses, monitoring route and management access without changing rules. |
| Storage | Match mount device/UUID, filesystem, encryption, ownership, free space and inodes. Confirm data is not on temporary/overlay storage. Separate Kafka metadata and partition storage. Never format or mount an unknown device. |
| Inventory | Use the sanitized metadata plan in inventory-evidence.md. OPS2 supplies duplicate stateful workload/PV/PVC/Argo inventory; no delete/prune/cutover. Record all results with timestamp, source SHA and evidence tag. |
| Backup | Complete the backup manifest, off-host retrieval, key recovery and isolated restore proof before service changes. No VM snapshot or same-host copy as the sole backup. |
| PostgreSQL/PgBouncer | Verify versions, service database ownership, extension/collation/schema compatibility, TLS on both hops, prepared statements/locks and approved pool sizing. Test readiness and per-service auth through the pooler; deny direct DB access from application sources. |
| Redis | Verify version, ACL/TLS, memory/eviction, persistence decision and restricted source. Gateway owner approves algorithm/key/TTL/failure policy before burst/429, concurrent-client, restart and outage tests. |
| Kafka | Determine actual version/distribution, KRaft versus ZooKeeper, cluster/node IDs, quorum, storage, listener security and advertised reachability. Inventory topics/retention/ACLs, group offsets and lag. A ZooKeeper or incompatible cluster requires a separate supported migration plan; never format or rewrite IDs. |
| MinIO | Verify distribution/version, mounts, TLS, console isolation, IAM, bucket bootstrap owner, versioning/lifecycle and object backup. Use a designated test bucket for approved upload/read/checksum/delete; never use user objects. |
| Connectivity | OPS2 validates actual VM2 egress and Secret/CA wiring to each verified client endpoint. A bootstrap-only Kafka connection is insufficient; test advertised brokers. No controller/admin endpoint exposure. |
| E2E | With service owners, test VM1 to VM2 application/Gateway to VM3; capture sanitized trace/correlation IDs and readiness. Run approved Kafka producer/consumer, partition ordering, offsets/lag, restart durability and retry tests on a disposable topic. |
| Acceptance | Record backup age/restore evidence, integrity, authentication denials, service restart behavior and signed go/no-go per service. Stop on any mismatch; no uncontrolled bulk cutover. |

## Host service and observability requirements

Before installation, verify OS and runtime/package/JVM compatibility and selected
immutable artifacts. Use dedicated non-root service users, least-privilege data
and TLS/secret file permissions, mount dependencies and the existing approved
firewall tool. No port is publicly exposed by default. Resolve runtime socket,
PID and logging directories against the unit sandboxes; the current units are
drafts, not version-tested deployment files. PostgreSQL and Redis notify units
require binaries/configuration that support systemd notification; verify this
before selecting Type=notify. Ordering alone does not prove readiness.

Collect service journals with secret/payload redaction and approved retention.
Coordinate with H3 for host disk/inodes, memory, certificate expiry and service
health; PostgreSQL WAL/connections/backup age; PgBouncer waiting clients and pool
exhaustion; Redis memory/evictions/rejections; Kafka controller health, lag, ISR
and disk; MinIO capacity/errors and backup age. Exporter versions, bind addresses,
ports, scrape routes, authentication, alert thresholds and on-call owner remain
TBD — REQUIRES VM VERIFICATION. No H3 configuration is changed by OPS3.

## Rollback and troubleshooting

Phase 1 rollback is a reviewed Git revert only. During Phase 2, preserve original
runtime/data and configuration backups. Diagnose mounts and journal metadata,
then DNS/TLS/authentication, then service readiness and client compatibility.
Do not repair failures by widening ACLs, disabling TLS, exposing management ports,
rewriting cluster IDs, resetting offsets or running business migrations.

Before new writes, reverting configuration/traffic still requires owner approval
and a healthy source. After divergence, stop writers under the maintenance plan
and select forward recovery or explicit reconciliation with service owners;
never overwrite new data or automatically redirect traffic to a stale source.
