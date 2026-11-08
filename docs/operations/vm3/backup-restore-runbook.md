# VM3 Backup and Restore Runbook

**Phase 1 status:** design only; no live backup or restore was run. Off-host target,
key custody, retention, RPO and RTO are `UNKNOWN`. `LIVE_VERIFIED=false`.

## Principles

- Backups are technology-aware and encrypted before leaving VM3.
- Use supported logical/physical backup procedures, not raw online filesystem copies of
  PostgreSQL, Kafka, or MinIO volumes.
- Keep backup encryption keys separate from VM3 and test key recovery under dual control.
- Store manifests with version, source identity, timestamp, checksum and retention class,
  but never credentials, payloads, database rows, Kafka messages, object content or keys.
- A restore is performed in isolated infrastructure first. It is not an automatic rollback
  and must not overwrite a live source after new writes.

## Component plans

### PostgreSQL and PgBouncer

Use a consistent PostgreSQL backup/PITR design selected after live version/WAL/storage
inventory. Capture database-level backups for each service, role/grant metadata, extension
and collation compatibility, and WAL archive status. PgBouncer configuration is backed up
as configuration metadata; active connections are not data. Restore PostgreSQL first,
validate schema/migrations/counts/constraints/sequences in isolation, then restore the
pooler configuration and test service-specific credentials.

### Kafka KRaft

Back up KRaft metadata and partition logs using a supported, version-compatible procedure
and manifest the cluster ID, server version, log directories and topic/partition scope.
A single-node cluster has no replica-based recovery. Do not copy raw live volumes or
restore into a populated directory until compatibility and data disposition are approved.
Validate broker metadata, topics, offsets and an approved test record in isolation; never
reset or overwrite business offsets as a restore shortcut.

### Redis

Redis is non-authoritative limiter state for the future Gateway use case. Choose RDB/AOF,
retention and encryption only after the Gateway ADR and live durability requirement. A
restart may reset rate counters by design; document this separately from database/object
recovery. Do not treat Redis as a source of business records.

### MinIO/S3

Use MinIO/S3-supported replication or object backup with version/checksum metadata,
bucket policy/versioning/lifecycle configuration and IAM metadata. Do not copy an active
filesystem without a consistency procedure. Restore to an isolated bucket/endpoint,
validate checksums and least-privilege access, then test pre-signed URL behavior without
exposing object content in evidence.

## Required owner inputs

Before applying any backup timer, R5 must record the approved off-host destination,
encryption algorithm/key custody and escrow, retention/immutability policy, bandwidth and
capacity budget, backup age alert, RPO/RTO, restore authority, and a maintenance window.
Values are intentionally `UNKNOWN` until approved; no endpoint or key is guessed.

## Backup execution contract for the future operator

Before each run, confirm source identity, approved version/tool compatibility,
free staging space, off-host reachability and destination authorization. Use a
new run identifier and exclusive destination creation; never overwrite a prior
backup or delete generations during upload. Run as a dedicated least-privilege
backup account using protected credential files or the approved secret store;
never put passwords in arguments, logs or committed environment files.

| Component | Backup scope and consistency | Verification before marking successful |
|---|---|---|
| PostgreSQL | Each service database plus protected role/grant metadata; select logical backup or a version-compatible physical base backup with continuous WAL for approved PITR. Record exact restore point and required WAL range. | Supported archive inspection, encrypted transport/storage, checksum on retrieved artifact; physical backup verification where supported; isolated restore and application-owned integrity checks. A logical dump alone does not provide PITR. |
| PgBouncer | Versioned configuration, database mappings and TLS/auth references; secret material stays in separate encrypted custody. No active pool/session backup. | Parse with the selected installed version in isolation; compare routing, authentication compatibility, pool mode and grants after the database restore. |
| Kafka | Approved consistent capture of metadata and partition logs with cluster/node identity, topic configuration and group-offset requirements. Select a version-supported procedure after inventory; no generic online volume-copy script. | Manifest/hash completeness, metadata/log compatibility, isolated broker recovery and expected offsets/replay. One-node outage may lose records beyond the last recoverable point. |
| Redis | RDB/AOF and ACL/configuration only if approved by the limiter durability decision; otherwise document deliberate counter reset and recovery policy. | Format/version checks in isolation, ACL/TLS and TTL/reset behavior. Never import stale counters into the live limiter without the Gateway owner's decision. |
| MinIO | Objects and versions, checksum manifest, bucket versioning/lifecycle/policy and protected IAM/configuration metadata through a supported method. Replication deletions must not erase the independent backup. | Retrieve sample objects to an isolated target and compare checksums/version inventory and policy denial. Replication alone is not proof of recoverability or immutable retention. |

Store source identity, backup tool/server versions, start/end times, consistent
restore point, object/archive checksums, encrypted artifact location, key ID
(never key), completion state and restore drill reference in the protected
manifest. Verify retrieval/decryption with separate recovery credentials before
claiming success. Publish only sanitized status/age to monitoring.

## Recovery sequence and failure handling

1. Obtain recovery approval, restore point and isolated target identity. Protect
   the current source, original backup and any new writes; halt application writes
   only under the approved maintenance plan. Verify key recovery and checksums.
2. Verify target mounts, capacity, ownership, compatible binaries, TLS and secret
   references. No automatic format, package upgrade or overwritten destination.
3. Restore PostgreSQL into an empty isolated target using the selected method;
   validate service databases, grants, extensions, schema history, constraints
   and sequences. Restore PgBouncer routing after database readiness.
4. Recover Kafka with its separately approved metadata/log procedure. Validate
   cluster identity, topics, group offsets and replay before enabling consumers.
   Recover MinIO objects/configuration and verify versions/checksums. These may
   proceed independently while application writers remain gated.
5. Restore Redis only if required; otherwise approve limiter reset semantics.
   Validate VM2 TLS/authentication and dependency readiness before controlled
   application smoke tests and a separate cutover approval.
6. On checksum, key, WAL, offset or version mismatch: stop; quarantine the failed
   isolated target and retain evidence. Retry into a new target from a verified
   artifact after diagnosis. Keep the last good backup; never silently fall back
   to an older restore point or delete partial evidence.

Recovery can require downtime and can lose writes newer than the selected
restore point. RPO/RTO and retention are unapproved, so no recovery-time or
data-loss guarantee is made. Timer templates remain inactive until a tested,
non-overwriting backup executable, schedule, destination and restore proof exist.

## Restore acceptance

A restore passes only when the isolated target has: verified checksums; service-specific
PostgreSQL schema/constraint/sequence checks; Kafka metadata/topic/offset and approved
producer-consumer replay checks; MinIO object/version/checksum checks; configuration and
secret rotation checks; and an evidence record naming the source artifact and SHA without
including sensitive content. A failed restore stops cutover planning.

## Rollback boundary

Phase 1 source rollback is a Git revert. Phase 2 traffic rollback preserves the original
runtime and does not destroy new writes. If counts, constraints, offsets, checksums or
backup proof differ, stop and escalate; do not auto-truncate, rewind or overwrite data.
