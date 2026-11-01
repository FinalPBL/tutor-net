# JUST VM3 DATA — Phase 1, fresh DEV containers only

Target host: VM3 Ubuntu (`100.68.226.39` Tailscale); never deploy this to `microservice` VM2.
This is NOT a data migration or production-HA stack. Existing VM2 PostgreSQL/Redis/Kafka/MinIO data remains untouched.

## Guardrails
- Change RAM to >= 8 GiB for the full stack; VM3 initially had 3.3 GiB.
- Expand LVM only after taking a VMware snapshot; currently 39 GiB free in `ubuntu-vg`.
- Private-only by default: `.env.example` binds to 127.0.0.1; do not publish to all interfaces.
- `secrets/` and `.env` are generated on VM3 with mode 0600 and **never committed**.
- Docker volume `down -v` is FORBIDDEN during migration. Keep all VM2 PVC/PV intact.
- Kafka profile is a ONE-broker fresh DEV cluster; the existing source has 3 brokers, RF=3. Mirroring/cutover requires a distinct approved plan.
- The pinned GHCR MinIO image may require a `docker login ghcr.io` with read:packages permission; verify tag availability and health before exposing it.
- PgBouncer is optional (profile `pooler`) until it is smoke tested; source VM2 PgBouncer is currently unhealthy.
- MinIO `_FILE` settings and PgBouncer image behavior must be smoke tested with the actual pinned image; no assumption of readiness before testing.
- Source Kubernetes manifests and Argo CD `prune: true` still deploy data onto VM2. DO NOT remove them yet.

## Transfer only from Windows i7 repo
Extract bundle into `D:\\tutor-net-vm3` (repo's `infrastructure/compose/vm3-data/` and `docs/runbooks/`).
Commit branch `task/infra-vm3-data-stack`; human review before merge.

PowerShell from `D:\\tutor-net-vm3`:

```powershell
scp -r .\infrastructure\compose\vm3-data ubuntu@100.68.226.39:/home/ubuntu/
```

On VM3, after checking `hostname` and `hostname -I`:

```bash
sudo install -d -m 700 /opt/tutornet/vm3-data
sudo cp -a /home/ubuntu/vm3-data/. /opt/tutornet/vm3-data/
cd /opt/tutornet/vm3-data
sudo bash ./bootstrap-secrets.sh
sudo docker compose --env-file .env config -q
sudo docker compose --env-file .env up -d postgres redis
sudo docker compose --env-file .env ps
sudo docker compose --env-file .env exec postgres pg_isready -U tutornet_admin -d postgres
sudo docker compose --env-file .env exec redis sh -ec 'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli ping'
```

For PgBouncer later: `sudo docker compose --profile pooler up -d postgres pgbouncer-auth-init pgbouncer`; verify logs and actual SQL query.
For MinIO later: `sudo docker compose --profile objectstore up -d minio`; verify `curl -fsS http://127.0.0.1:9000/minio/health/live` (may need registry login).
For Kafka later: `sudo docker compose --profile kafka-dev up -d kafka`; test metadata and broker/controller health, then migration plan.

**Do not change VM3_BIND_IP to a non-loopback IP until Docker firewall policy, Tailscale ACLs, and routes have been checked.** Docker published ports may bypass UFW INPUT firewall defaults. Do not expose plaintext Kafka/Redis to untrusted networks.

When updating from Windows, keep `.env` and `secrets/` on VM3, never copy them to Git. `cp -a` may overwrite only files that are in the source tree; keep secrets exclusively on VM3.
