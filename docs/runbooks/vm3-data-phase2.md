# TutorNET VM3 — Phase 2: database-per-service, PgBouncer, MinIO, Kafka

**Scope**: new empty DEV resources on VM3; no VM2 data migration, no VM2 cleanup.

## Guardrails
- Work on Windows i7 Git workspace first; commit before shipping to VM3.
- Do not share credentials or copy `.env`/`secrets/` into Git.
- Physical data volumes from the previous Compose project are declared external.
- `name: tutornet-vm3-data` is the final project name, but use `-p just-vm3-data` while the existing old-name containers are running. This overrides `name:` deliberately.
- Do not run both Compose project names at once. Schedule a separately verified project rename/cutover.
- PostgreSQL does not publish port 5432: only PgBouncer does; only PgBouncer is connected to `pg_backend` alongside PostgreSQL.
- Publish PgBouncer only on localhost until private-network and Tailscale ACL policy have been reviewed.

## Windows deployment
From `D:\tutor-net-vm3`, commit/rebase/push and then:

```powershell
scp -r .\infrastructure\compose\vm3-data ubuntu@100.68.226.39:/home/ubuntu/
```

## VM3 execution
**Before changing Compose**, take a VM snapshot or an independent consistent database/volume backup. Do not delete any volume.

```bash
sudo cp -a /home/ubuntu/vm3-data/. /opt/tutornet/vm3-data/
cd /opt/tutornet/vm3-data
sudo bash ./database/create-service-dbs.sh  # first only when PostgreSQL is available
```

The above example is ordered by operation, but new database secrets are created inside the DB script. To avoid PgBouncer auth-init failing due to missing secrets, first run the DB script against the existing PostgreSQL, then recreate PostgreSQL with the new `pg_backend` network and start the auth-init/PgBouncer.

```bash
sudo bash ./database/generate-minio-profile-secret.sh
sudo docker volume create tutornet-vm3-data_minio_data
sudo docker volume create tutornet-vm3-data_kafka_data
sudo docker compose -p just-vm3-data --env-file .env config -q
sudo docker compose -p just-vm3-data --profile pooler --env-file .env up -d postgres
sudo docker compose -p just-vm3-data --profile pooler --env-file .env up -d --force-recreate pgbouncer-auth-init pgbouncer
sudo COMPOSE_PROJECT=just-vm3-data bash ./database/verify-service-dbs.sh
```

Some stages may trigger a short PostgreSQL/PgBouncer restart due to changed network attachments. **Do not interrupt active users**; this is for initial empty DEV only.

## MinIO (profile-assets)
```bash
sudo docker compose -p just-vm3-data --profile objectstore --env-file .env up -d minio
curl -fsS --max-time 10 http://127.0.0.1:9000/minio/health/live
sudo COMPOSE_PROJECT=just-vm3-data bash ./minio/bootstrap-profile.sh
```

If the pinned GHCR image is not accessible, arrange a `read:packages` GitHub token through Docker login, not source files.
Do not use the root MinIO credentials in the profile application.

## Kafka (only after >=8 GiB RAM)
```bash
free -h
sudo docker compose -p just-vm3-data --profile kafka-dev --env-file .env up -d kafka
sudo docker compose -p just-vm3-data --profile kafka-dev --env-file .env exec -T kafka \
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --create --if-not-exists \
  --topic tutornet.dev.smoke --partitions 1 --replication-factor 1
sudo docker compose -p just-vm3-data --profile kafka-dev --env-file .env exec -T kafka \
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --describe --topic tutornet.dev.smoke
```

One-broker KRaft Kafka cannot host source topics requiring RF=3; do not restore from VM2 without an explicit migration plan. External advertised listeners currently use localhost and are **not** remote-client ready.

## Only when phase 2 is proven
- Plan project rename from `just-vm3-data` to `tutornet-vm3-data`; stop old project before starting new project, using the unchanged external volumes, checking for no duplicate host-network listeners. MinIO/Kafka volumes already use the final names.
- Create per-service Kubernetes Secret references and set JDBC `jdbc:postgresql://<private-PgBouncer-endpoint>:5432/identity_db` (etc.).
- Enable client access through private network/Tailscale with policy; prevent all direct PostgreSQL ingress.
- Spring Boot runtime `DB_URL=jdbc:postgresql://<PgBouncer>:5432/profile_db` (etc.); for Flyway use a separate `spring.flyway.url=jdbc:postgresql://<PgBouncer>:5432/profile_db_flyway` with session pooling. Keep Flyway `user/password` aligned to service-owned DB role, and ensure migration job concurrency is controlled.
- Backup/restore real VM2 data, validate, cut over workloads, then cleanup in separate PR.
