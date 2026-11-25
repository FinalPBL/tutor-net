# Kafka KRaft Readiness Matrix

`LIVE_VERIFIED=false` for every row until an approved Phase 2 read-only inventory and
controlled test produce evidence. `EXAMPLE` values are not deployed endpoints.

| Gate | Evidence/status | Required proof | Owner | Phase |
|---|---|---|---|---|
| VM3 identity, OS, time, systemd | `UNKNOWN / NOT_READY` | redacted host identity and service-owner inventory | R1 | 2 preflight |
| Kafka installed/runtime owner | `UNKNOWN / NOT_READY` | binary/container/process/systemd metadata | R3 | 2 preflight |
| Current version/distribution | `UNKNOWN / NOT_READY` | version and immutable artifact evidence | R3 | 2 preflight |
| Current mode | `UNKNOWN / NOT_READY` | `process.roles`, quorum and ZooKeeper metadata | R3 | 2 preflight |
| Existing cluster ID/data disposition | `UNKNOWN / NOT_READY` | cluster ID, metadata and partition-log evidence; approved preserve/migrate/no-data disposition | R1/R3 | 2 gate |
| KRaft target | `DEC / SOURCE_REVIEWED` | owner prompt specifies KRaft for a new compatible cluster; runtime-owner ADR remains proposed; one combined broker/controller, explicitly non-HA | R1/R3 | 1 |
| Metadata persistence | `UNKNOWN / NOT_READY` | separate absolute persistent `metadata.log.dir` mount, owner/mode, capacity | R3/R5 | 2 gate |
| Partition persistence | `UNKNOWN / NOT_READY` | separate absolute persistent `log.dirs` mount, owner/mode, capacity | R3/R5 | 2 gate |
| Temporary/overlay exclusion | `DEC / CONFIG_READY` | policy test rejects `/tmp` and container-overlay paths | R5/R6 | 1 |
| Listener/DNS contract | `UNKNOWN / NOT_READY` | private DNS, advertised client listener, TLS SAN and VM2 route | R1/R5 | 2 gate |
| Security | `UNKNOWN / NOT_READY` | TLS/SASL/ACL policy, rotation and no-controller exposure to VM2 | R5 | 2 gate |
| Topics and retention | `UNKNOWN / NOT_READY` | metadata-only catalog, capacity model and approved topic owners | R3 | 2 gate |
| Consumer offsets/lag | `UNKNOWN / NOT_READY` | group metadata and replay plan without payload capture | R3 | 2 gate |
| Client compatibility | `UNKNOWN / NOT_READY` | application client versions, acks/idempotence and supported upgrade path | R3/service owners | 2 gate |
| Backups | `UNKNOWN / NOT_READY` | encrypted off-host metadata/log backup method and key custody | R5 | 2 gate |
| Restore | `UNKNOWN / NOT_READY` | isolated restore rehearsal with record/offset integrity checks | R5/R3 | 2 gate |
| Monitoring | `UNKNOWN / NOT_READY` | disk, broker/controller health, lag, ISR and backup-age alerts | R5/H3 | 2 gate |
| Single-node internal topics | `UNKNOWN / NOT_READY` | approved offsets/transaction-topic replication and min-ISR settings for one broker; test Profile consumer/outbox restart behavior | R3/service owners | 2 gate |
| Production topic catalog | `UNKNOWN / NOT_READY` | approved topic/group/partition/retention/ACL catalog; no local `NewTopic` bean is production provisioning | R3/service owners | 2 gate |
| Phase 2 test | `DEC / NOT_READY` | approved non-production topic producer/consumer/restart/retention test | R3/R6 | 2 |

## Single-node limitations

One broker/controller on one VM is not HA, regardless of process count. A replication
factor or min ISR of one means a disk/VM failure can lose or make unavailable the only
copy. KRaft metadata and partition logs have different durability roles; both must be
backed up with a supported method. No external database or object store is required for
ordinary Kafka persistence.
