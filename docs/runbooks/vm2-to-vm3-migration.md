# JUST — VM2 -> VM3 migration gates

1. Record VM2 Kubernetes API health and Node InternalIP; preserve temporary old-IP alias until restart/rollback tested.
2. Take new etcd snapshot and copy its encrypted backup OFF VM2. etcd snapshot is NOT the PostgreSQL/Kafka/Redis/MinIO data backup.
3. Capture full application-level backups with data consistency and recovery validation:
   - PostgreSQL: roles, databases, grants, logical dump or continuous replication; verify restore to empty VM3 DB.
   - Redis: identify primary via Sentinel, snapshot/AOF consistency, TTL/sample counts, replication or controlled write freeze.
   - MinIO: buckets, objects, policies, versioning, metadata; sync and reconcile without destructive `--remove`.
   - Kafka: existing 3-broker RF=3 cluster; inspect topics, offsets, producers, consumer groups; mirror/recreate with explicit new RF and lag verification. A single VM3 broker is NOT compatible with RF=3 topic creation.
4. Update VM2 backend connection targets through Git and review cutover; use VM3 VPN/private IP, not public Funnel.
5. Test every critical application path and data read/write, with rollback triggers documented.
6. Only then prepare separate VM2 clean-up PR. Argo CD root tracks `dev`, prune=true, selfHeal=true.
7. Retain all old PVC/PV and rollback artifacts until approved retention period; do not run `kubectl delete pvc`, `kubectl delete pv`, `docker compose down -v`.
8. Rotate the K3s server token previously disclosed; secure snapshot/token pairs, refresh recovery copies.
