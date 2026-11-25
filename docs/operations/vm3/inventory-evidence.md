# VM3 Phase 1 Inventory Evidence

**Status:** `SOURCE_VALIDATED=true`, `CONFIG_READY=false`, `LIVE_VERIFIED=false`
**Capture context:** 2026-11-07 source-only reconciliation with fetched origin/dev; no approved SSH or read-only runtime output was supplied.
**Repository SHA:** `37c33edead010230f7f013687eadc7a2555893d8`
**Evidence rule:** repository intent is not runtime proof. Source-validation results
are recorded in [phase1-verification.md](phase1-verification.md); unknown runtime
settings mean the package is not deployable.

## Evidence tags

- `LIVE`: direct, timestamped, redacted runtime observation. None collected.
- `GIT`: current repository file or configuration evidence. It does not prove deployment.
- `HIST`: historical document or dated prior report. It is reference only.
- `DEC`: owner-approved target decision or Phase 1 proposal.
- `UNKNOWN`: not established by the available evidence.

## Repository inventory

| Area | Evidence | Finding |
|---|---|---|
| Workspace ownership | `AGENTS.md`, `infrastructure/README.md` | `GIT`: deployment artifacts belong under `infrastructure/`; business source was not changed. |
| Original requirements | `D:/tutor-net-ops-kit/prompts/OPS-VM3.md` | `DEC`: reviewed two-phase ownership and KRaft requirements; current session explicitly prohibits Phase 2 and merge. |
| Historical runbook | `TutorNet_DevOps_IaC_Audit_Migration_Agent_Runbook_2026-11-06.docx` in the external ops kit | `HIST`: reviewed stateful/migration/backup requirements; historical addresses and deployment claims are not live evidence. |
| Host runtime | `infrastructure/host/` | `GIT`: HAProxy, network plan, and an Argo port-forward unit exist. No VM3 stateful service unit exists. |
| Compose | `infrastructure/compose/README.md`, `services/profile-service/compose.yaml` | `GIT`: Compose is local/CI convenience. Profile local Compose has Postgres 17, Kafka 4.1.0 KRaft, and MinIO; it is not VM3 evidence. |
| Kubernetes | `infrastructure/kubernetes/` | `GIT`: current dev includes H3 telemetry and approved VM2 local-path PVCs, plus the Kustomize/Argo foundation and Profile base. No VM3 business-stateful resources were added. |
| Argo ownership | `infrastructure/kubernetes/gitops/bootstrap/tutornet-root.yaml` | `GIT`: root application targets branch `dev` and has automated prune/self-heal. VM3 resources must remain outside this tree. |
| Data boundary | `infrastructure/host/network/FIREWALL-MATRIX.md` | `GIT`: application traffic is intended for PgBouncer; direct application-to-PostgreSQL access is denied. |
| Application contracts | `services/profile-service/src/main/resources/application.yml`, `ProfileKafkaConfiguration.java` | `GIT`: service consumes configured Kafka and MinIO endpoints; local/test topic creation is not production broker provisioning. |
| Ansible | repository search | `UNKNOWN` before this Phase 1 package; no existing VM3 Ansible layout was found. |
| VM2 live workloads | no approved inventory | `UNKNOWN`: duplicate stateful workloads, PVCs, and Argo application state were not inspected live. |
| VM3 live services | no approved inventory | `UNKNOWN`: host identity, processes, versions, mode, storage, listeners, ACLs, and data are not verified. |

## Safe read-only inventory required before Phase 2

An owner-approved runner must collect sanitized metadata only, with target identity and
pinned host key recorded outside secrets. It must not print credentials, key material,
password-bearing URLs, database rows, Kafka payloads, object contents, or Kubernetes
`Secret.data`.

### VM3 host

The operator runner may use read-only equivalents of the following commands after
verifying the target host and pinned host key. Capture sanitized metadata only; do not
copy command output containing credentials or private configuration:

```text
hostnamectl status
uname -a
ip -br link
ip route
findmnt -o TARGET,SOURCE,FSTYPE,OPTIONS
lsblk -o NAME,UUID,FSTYPE,SIZE,MOUNTPOINTS
df -hPT
systemctl list-units --type=service --all
ss -lntup
```

For a container runtime, metadata-only alternatives are `docker ps --format ...` or
`podman ps --format ...`; do not inspect environment variables, mounts containing secrets,
logs, or container data. For each component, use its version/status command only when it
is documented as read-only and redact endpoint credentials.

- hostname/FQDN, OS/kernel, architecture, time synchronization, MAC/NIC/routes/DNS;
- filesystem/mount/device/UUID/encryption/capacity/free-space/inode facts;
- systemd unit/process/container metadata, package version metadata, listening sockets,
  firewall rules, and VM2 reachability;
- service accounts, file ownership/mode, TLS certificate subject/SAN/expiry metadata;
- backup target reachability metadata without exposing credentials.

### Kafka metadata-only inventory

Use the installed distribution's read-only equivalents of `kafka-storage.sh info`,
`kafka-configs.sh --describe`, `kafka-topics.sh --describe`, and
`kafka-consumer-groups.sh --describe` only after confirming their version and target.
Do not run `kafka-storage.sh format`, topic create/alter/delete, consumer offset reset,
or any command that writes metadata.

- distribution and server/client version, process owner and runtime source;
- `process.roles`, `node.id`, `controller.quorum.*`, cluster ID;
- metadata log directory and partition `log.dirs` (paths only);
- listeners/advertised listeners and security protocol names (no secrets);
- controller/broker reachability, ZooKeeper presence if any, systemd/container owner;
- topic names, partition count, replication factor, min ISR, retention and log sizes;
- consumer-group names, committed offsets, lag, producer acknowledgements/idempotence;
- ACL/security mode and application client versions; never capture message payloads.

### VM2/K3s duplicate-runtime inventory

OPS-VM2 should use read-only equivalents of `kubectl get` for Deployments, StatefulSets,
DaemonSets, Services, PVC/PV claims, Argo Applications/ApplicationSets, and relevant
NetworkPolicies, with `-o name`/sanitized metadata rather than Secret data or pod logs.

Request OPS-VM2 to provide a redacted read-only inventory of Deployments, StatefulSets,
DaemonSets, Services, PVC/PV claims, Argo Applications/ApplicationSets, and relevant
NetworkPolicies for PostgreSQL, PgBouncer, Redis, Kafka, ZooKeeper, MinIO, and backup
workloads. Do not delete, prune, scale down, or redirect any object during discovery.

## Gap register

| Gap | Status | Required owner/evidence | Phase |
|---|---|---|---|
| VM3 identity/access and current runtime owner | `UNKNOWN` | R1 + operator-approved host inventory | 2 preflight |
| Existing Kafka mode/data/cluster ID and compatibility | `UNKNOWN` | R3 metadata-only inventory; reconcile one-node internal-topic replication/min-ISR settings with Profile's outbox/consumer requirements | 2 preflight |
| Existing Postgres/PgBouncer databases, roles, extensions, pool mode | `UNKNOWN` | R2 sanitized inventory | 2 preflight |
| Redis use, persistence, ACL/TLS, memory policy | `UNKNOWN` | R4 + Gateway owner contract | 2 preflight |
| MinIO version/distribution, buckets, objects, PV and IAM | `UNKNOWN` | R4 sanitized inventory | 2 preflight |
| VM2-to-VM3 DNS, routes, CIDRs, TLS SANs, firewall | `UNKNOWN` | R1/R5 network evidence | 2 preflight |
| Backup target, encryption keys, retention, RPO/RTO, restore proof | `UNKNOWN` | R5 restore design and rehearsal | 2 gate |
| VM1 TLS ownership | `UNKNOWN` | Current GIT HAProxy TCP passthrough/Traefik TLS conflicts with the target VM1 TLS statement; R1/H1 must reconcile certificate and ACME ownership | 2 architecture gate |
| VM2 egress contract | `UNKNOWN` | Existing GIT staging policy references in-cluster `tutornet-infra`/PgBouncer and does not cover VM3 Kafka/MinIO/Redis; OPS-VM2 must supply actual VM2-to-VM3 DNS/CIDR/NetworkPolicy rules without duplicate stateful workloads | 2 network gate |
| Profile Argo composition | `UNKNOWN` | Current GIT root Kustomization does not compose the Profile base; OPS-VM2 must confirm immutable image/config/Secret composition and deployment sequencing before endpoint wiring | 2 integration gate |
| MinIO bucket bootstrap | `UNKNOWN` | R4/service owner must choose pre-created least-privilege bucket/prefix and version/lifecycle owner; current Profile code may call `makeBucket`, so the owner must either pre-create the canonical bucket and remove that behavior or explicitly approve narrowly scoped bucket-create permission; no root bootstrap is implied | 2 data gate |
| Runtime owner approval and maintenance window | `UNKNOWN` | owner approval ID and signed runner | 2 gate |

## Phase status

Phase 1 can produce reviewable configuration contracts and validation tests. It cannot
prove a broker, database, Redis endpoint, S3 endpoint, backup, restore, or migration is
running. `LIVE_VERIFIED` remains false until the owner-approved Phase 2 evidence exists.
