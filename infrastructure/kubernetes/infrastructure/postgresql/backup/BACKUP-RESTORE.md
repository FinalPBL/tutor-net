# PostgreSQL Backup and Restore

## Runtime

- Namespace: `tutornet-infra`
- CronJob: `postgresql-backup`
- Schedule: `02:00 Asia/Ho_Chi_Minh`
- PVC: `postgresql-backup-data`
- PV: `tutornet-postgresql-backup`
- Host path: `/srv/tutornet/backups/postgresql`
- Retention: 14 days
- Reclaim policy: `Retain`

## Backup files

Each backup creates:

```text
postgresql-<UTC timestamp>.dump
postgresql-<UTC timestamp>.dump.sha256
```

Backup flow:

```text
CronJob
  -> Job
  -> pg_dump
  -> SHA256 verification
  -> pg_restore --list verification
  -> /srv/tutornet/backups/postgresql
```

Inspect backups:

```bash
sudo ls -lah /srv/tutornet/backups/postgresql
```

Verify checksum:

```bash
cd /srv/tutornet/backups/postgresql
sudo sha256sum -c postgresql-<timestamp>.dump.sha256
```

## Restore verification

A backup is considered verified only after a real restore succeeds.

Restore tests must use a temporary database:

```text
tutornet_restore_test
```

Never restore a test backup directly over the active database.

The verified restore procedure is:

1. Verify SHA256.
2. Validate the archive with `pg_restore --list`.
3. Create `tutornet_restore_test`.
4. Restore the dump.
5. Connect using `psql`.
6. Inspect schemas and tables.
7. Drop the temporary database.

## Disaster recovery limitation

Backups currently reside on the same Ubuntu VM as PostgreSQL.

This protects against database-level failures but does not protect against complete VM or physical disk loss.

Off-host backup is required later for full disaster recovery.
