# VM3 Redis Sentinel + AOF/RDB (DEV, one host)

## Scope and limitations

- 3 Redis processes on VM3 host ports 6379, 6380, 6381; 3 Sentinels on 26379, 26380, 26381; quorum 2.
- Docker host-network mode avoids Sentinel Docker bridge/NAT discovery problems. Each process binds only `127.0.0.1` plus `VM3_REDIS_HOST_IP` (current Tailscale IPv4).
- `redis-0` mounts the **same Docker named volume** `just-vm3-data_redis_data` as the previous VM3 standalone Redis service. NEVER use `down -v`.
- Redis has AOF `appendonly yes` / `appendfsync everysec` and RDB snapshots `save 900 1`, `save 300 10`, `save 60 10000` on all nodes.
- All instances share an initial bootstrap secret `secrets/redis_password`. This is **not** service-level ACL segmentation; do not give the shared admin password to the whole DEV team. Add scoped Redis ACL users and scoped Sentinel discovery users before broader access.
- Host networking is not container network isolation; require Tailscale Grants + host exposure review. Do NOT use Tailscale Funnel; no public DNS/proxy exposure.
- A single VM is one failure domain: Sentinel on one host tests process failover, **not** host high availability; async replication/AOF do not replace off-VM backups.
- If a Sentinel-promoted primary exists and all Sentinels are unavailable during full machine startup, automated Redis redis-0 fallback must not be trusted for writes; verify Sentinel consensus before enabling clients.
- Never use this procedure to migrate source VM2 Redis data blindly. Perform separate synchronized RDB/AOF migration with a client-write cutover plan.

## Windows (source of truth)

All configuration changes are created and reviewed in `D:\tutor-net-vm3`, branch `task/infra-vm3-data-stack`. Git commit/push before copying files to VM3. `.env` and `secrets/` exist ONLY on VM3.

## VM3 preflight, backup, deploy

Before copying new Compose files, verify VM3 hostname and Tailscale IP, inspect memory and check if the existing Redis is loaded with actual data. Ensure an off-VM application backup exists for any real data. In a fresh bootstrap stack:

```bash
cd /opt/tutornet/vm3-data
sudo docker compose --env-file .env exec -T redis sh -ec   'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli INFO persistence | grep -E "aof_enabled|rdb_last_bgsave_status|aof_last_bgrewrite_status"'
sudo docker compose --env-file .env stop redis
```

Copy the **Git-reviewed** `vm3-data` tree from Windows to VM3 `/home/ubuntu/vm3-data`, then:

```bash
cd /opt/tutornet/vm3-data
sudo cp -a /home/ubuntu/vm3-data/. .
sudo sh -c 'grep -q "^VM3_REDIS_HOST_IP=" .env || echo "VM3_REDIS_HOST_IP=100.68.226.39" >> .env'
sudo docker compose --env-file .env config -q
sudo docker compose --env-file .env up -d redis-0 redis-1 redis-2
sudo docker compose --env-file .env up -d sentinel-0
sudo docker compose --env-file .env up -d sentinel-1
sudo docker compose --env-file .env up -d sentinel-2
sudo docker compose --env-file .env ps
```

`redis-0` volume holds pre-existing Redis bootstrap data; `redis-1` and `redis-2` have separate volumes. `sentinel-0..2` have separate persistent config volumes. Startup should be sequential and health verified; note all three Sentinel processes reside on same VM.

## Verify (do not paste secrets)

```bash
cd /opt/tutornet/vm3-data
sudo docker compose --env-file .env exec redis-0 sh -ec   'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli -h 127.0.0.1 -p 6379 INFO replication | grep -E "role:|connected_slaves:"'
sudo docker compose --env-file .env exec sentinel-0 sh -ec   'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli -h 127.0.0.1 -p 26379 SENTINEL get-master-addr-by-name tutornet-master'
sudo docker compose --env-file .env exec sentinel-0 sh -ec   'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli -h 127.0.0.1 -p 26379 SENTINEL ckquorum tutornet-master'
sudo docker compose --env-file .env exec redis-0 sh -ec   'REDISCLI_AUTH="$(cat /run/secrets/redis_password)" redis-cli -h 127.0.0.1 -p 6379 CONFIG GET appendonly appendfsync save'
```

Expected initial primary 6379, two replicas, `OK ... usable Sentinels`, `appendonly yes`, `appendfsync everysec` and configured `save` schedules. For off-VM DEV clients, Sentinel discovery returns `100.68.226.39` and one of ports 6379-6381; Tailscale Grants need both 3 Sentinel AND 3 Redis ports. Apps must have a Sentinel-aware client (e.g. Spring Data Redis with Lettuce). Client should access a least-privilege credential, not bootstrap admin password.

## Controlled failover test

Do this only on an empty DEV stack with no active writers and after verifying all three Sentinels agree and replicas are connected. Plan to remove no data; stop one container, inspect Sentinel new primary, then start it back and verify replication topology. Test during a maintenance window. Never test failover on VM2 production/source stack.
