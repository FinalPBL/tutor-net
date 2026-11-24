# VM3 Kafka KRaft Decision and Audit Plan

**Decision status:** `DEC` target proposed; `LIVE_VERIFIED=false`; current VM3 state is `UNKNOWN`.
**Repository evidence SHA:** `37c33edead010230f7f013687eadc7a2555893d8`
**Phase:** source-only Phase 1; no broker or topic operation is authorized.

## Evidence boundary

The only Kafka deployment-like evidence is `services/profile-service/compose.yaml`:
Apache Kafka `4.1.0`, `node.id=1`, `process.roles=broker,controller`, one controller voter,
replication/min-ISR values of `1`, and a named local volume mounted at
`/tmp/kraft-combined-logs`. This is `GIT` local development evidence, not proof of VM3
version, mode, cluster ID, storage, topics, offsets, ACLs, or runtime health.

Profile's `ProfileKafkaConfiguration` creates topics only for `local` and `test` profiles.
Its topic names are application contract candidates, not permission to provision or alter
production topics. Historical reports are `HIST` only and do not establish live state.

## Decision

1. The target for a newly built compatible VM3 cluster is Apache Kafka **KRaft** with a
   combined `broker,controller` process on one VM3 node.
2. This topology is **single-node and NOT HA**. Several processes/controllers on one VM
   do not create independent failure domains. Replication factor and min ISR of one do
   not provide fault tolerance.
3. Partition logs and KRaft metadata require distinct, verified persistent host storage:
   `log.dirs` for partition logs and `metadata.log.dir` (or the documented equivalent)
   for controller metadata. Neither may use `/tmp`, container overlay, or an unverified
   mount. The metadata log is not a replacement for partition-log durability.
4. Ordinary Kafka persistence needs no PostgreSQL, Redis, MinIO, external metadata DB,
   storage plugin, Kafka Connect, tiered-storage plugin, or ZooKeeper. Add an integration
   only after an explicit business use case and ADR.
5. Do not copy the local Compose cluster ID, format a populated directory, rewrite IDs,
   copy raw Kafka volumes, truncate topics, reset offsets, upgrade, switch mode, or alter
   topics until live evidence and an approved migration plan exist.
6. If live evidence finds ZooKeeper or an incompatible Kafka version, stop and produce a
   supported staged migration/upgrade plan with compatibility tests. Do not perform a
   manual format or delete ZooKeeper data.

## Current disposition

**BLOCKED — RUNTIME VERIFICATION REQUIRED.** Installed VM3 Kafka version, mode
and data are unverified. The GIT Kafka 4.1.0 local reference is retained; no VM3
version, upgrade, plugin or migration is selected. No current ZooKeeper runtime
is established by Git. The generic Compose README still mentions ZooKeeper as
legacy scaffolding; it is not an installed stack. Static-voter configuration in
the draft template must be reconciled with the selected version and existing
quorum before future use.


| Question | Status | Required evidence |
|---|---|---|
| VM3 Kafka installed/running | `UNKNOWN` | redacted process/systemd/container inventory |
| Current server/distribution version | `UNKNOWN` | package/binary/container metadata |
| Mode: KRaft or ZooKeeper | `UNKNOWN` | config/process metadata and controller query |
| Cluster ID and metadata log | `UNKNOWN` | metadata-only query and path inventory |
| Partition log paths/capacity | `UNKNOWN` | mount/device/free-space evidence |
| Listeners/advertised listeners | `UNKNOWN` | sanitized configuration and DNS/TLS verification |
| TLS/SASL/ACL mode | `UNKNOWN` | security metadata without secrets |
| Topics/partitions/replication/retention | `UNKNOWN` | admin metadata only; never payloads |
| Consumer groups/offsets/lag | `UNKNOWN` | metadata-only group query |
| Backup/restore compatibility | `UNKNOWN` | encrypted backup manifest and isolated restore rehearsal |
| Target version/digest | `UNKNOWN` | select only after current-version compatibility review |

## Required configuration gates

A future config is `CONFIG_READY` only when the owner has approved the evidence-backed
contract template, including listener composition and one-node internal-topic settings;
version/digest, host mounts, listeners and advertised names, TLS/SASL/ACL policy, topic
catalog, retention/capacity budget, systemd ownership, monitoring, and encrypted backup
restore plan. Config readiness does not mean the broker is running.

The following values must remain unset/unknown until that gate:

- Kafka server version and immutable package/image digest;
- node ID, cluster ID disposition, quorum voter addresses and controller listener;
- VM2 client listener/DNS, advertised listeners, TLS certificate SANs and source CIDRs;
- metadata and partition-log mount paths, capacity/headroom and filesystem ownership;
- topic partitions/replication/min ISR/retention and consumer-group contracts;
- SASL/TLS/ACL policy and secret delivery/rotation.

### 2026-11-25 isolated hardening continuation

Application-side production defaults now fail closed on `SASL_SSL` with
`SCRAM-SHA-256`, and the dormant awsr-demo manifest wires broker/client TLS,
external secret references, and the Kafka authorizer. Disposable Skill and
Marketplace security integration tests passed their TLS/SASL/authorization
cases. This does not change the VM3 disposition: the broker was not activated,
ACL/user provisioning and rotation were not rehearsed, and the Bitnami KRaft
controller/user compatibility constraint remains an owner-review gate.

## Phase 2 non-production test plan

Use an approved disposable/test topic, never an unapproved business topic:

1. producer/consumer with approved client identity and ACL;
2. ordering within one partition and expected duplicate/at-least-once behavior;
3. committed offsets, consumer lag, producer `acks` and idempotence behavior;
4. controlled broker restart and persistence of approved test records;
5. timeout, unavailable-broker, authentication and authorization behavior;
6. retention expiry and disk-budget alert behavior;
7. backup/restore of metadata and partition logs using a supported Kafka procedure.

No payloads belong in Phase 1 evidence. No test may reset business offsets or mutate real
business topics unexpectedly.

## Data-loss and rollback controls

A single VM/disk failure can lose data since the last verified backup. KRaft metadata loss
can make partition logs inaccessible even when raw files remain. A wrong cluster ID or
format operation is destructive. Preserve the original runtime and data until a separately
approved cutover has passed integrity checks; never automatically truncate or roll back
new writes after divergence.
