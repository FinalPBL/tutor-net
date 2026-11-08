# PostgreSQL and PgBouncer VM3 Runbook

**Status:** Phase 1 readiness design; actual versions, databases, roles, extensions,
disks, pool mode and health are `UNKNOWN`. `LIVE_VERIFIED=false`.

## Ownership and boundary

VM3 owns the PostgreSQL instance, storage, host hardening, backup and PgBouncer. Each
TutorNET service owns one database and its Flyway migrations. No service may read another
service's tables or use cross-service foreign keys. VM2 application pods connect only to
PgBouncer; direct application-to-PostgreSQL access remains denied by the existing host
firewall design.

The Profile service's canonical migrations and optional outbox/inbox/idempotency tables
remain service-owned. Platform operators must not run business migrations or invent
schema/table names.

## Readiness gates

1. Record PostgreSQL major version, collation/locale, extensions, data size, WAL mode,
   listen addresses and TLS metadata without secrets or business rows.
2. Inventory each service database, role, ownership and grants; prove no cross-service
   grants. Record schema migration version and compatibility with the service client.
3. Select PgBouncer pool mode only after testing Flyway, JPA/Hikari transactions,
   prepared statements, advisory locks and graceful shutdown. Record pool limits,
   reserve pools, timeouts and admin access boundaries.
4. Select encrypted off-host backup/PITR, restore rehearsal, RPO/RTO and disk headroom.
5. Define private DNS, VM2 source CIDRs, TLS SANs, role-secret rotation and health probes.

All endpoints, versions, ports other than the technology-default `5432` example, CIDRs,
credentials and certificate names are `UNKNOWN` or `EXAMPLE / NOT VERIFIED`.

## Configuration and health contract

Choose exact package versions and immutable artifacts only after installed-version
inventory; local Postgres 17 is a compatibility reference, not a VM3 pin. Verify
the data mount's device/UUID, permissions, capacity and WAL location before
startup; no initdb or migration runs in this package. PostgreSQL listens only
on verified pooler/management interfaces. Host authentication must reject
unapproved databases, roles and source networks; no trust or public catch-all.
Use a non-superuser login per service, isolate database ownership and migration
privileges from ordinary application access where supported, and verify grants.

PgBouncer client TLS and backend TLS must verify the approved identities and
CA chains. Review PostgreSQL/PgBouncer version support for the chosen auth
method (including SCRAM compatibility); auth files/queries and certificate
keys use protected secret references and least-privilege access. No passwords
or generated authentication hashes are committed. Review pool mode, prepared
statements and locks with service owners. Derive pool/client/reserve limits
from measured concurrency and PostgreSQL connection budget; all sizes remain
TBD rather than copying local defaults.

Readiness requires the selected PostgreSQL readiness tool followed by an
authenticated, read-only query through PgBouncer as the service role. Process
liveness and a listening socket are insufficient. Check pool waiting clients,
database connection saturation, auth/TLS failures, disk/WAL usage and backup
age. If readiness fails, inspect sanitized journals, mount state and TLS/auth
metadata, then pool/backend connectivity. Preserve data; never bypass the
pooler, widen grants or disable certificate verification as an automatic fix.

## Migration plan (only if live evidence requires it)

Preserve the original source. First establish backup and isolated restore proof. Use a
consistent source freeze or supported replication method; never copy a live data directory
blindly. Restore into VM3, compare row counts only where approved, constraints, sequences,
Flyway history, extensions, ownership and application read/write checks. Switch one
service at a time after a go/no-go approval. New writes after cutover mean changing the
connection string back is not a data rollback; reconcile forward or stop on mismatch.

## Phase 2 checks

- PgBouncer TLS/auth and per-service role connectivity;
- Flyway validate/migrate in an isolated service database;
- JPA transaction, advisory-lock and pool-mode behavior;
- direct PostgreSQL deny test from VM2 application source;
- backup age, WAL and disk alerts;
- controlled restart/failure behavior and restore rehearsal.

No database creation, role grant, migration, connection redirect, or service restart is
authorized in Phase 1.
