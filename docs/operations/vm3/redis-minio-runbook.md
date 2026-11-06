# Redis and MinIO VM3 Runbook

**Status:** Phase 1 readiness design; current runtime, versions, disks, ACLs, buckets,
objects and policies are `UNKNOWN`. `LIVE_VERIFIED=false`.

## Redis — Gateway limiter only

The target use case is the VM2 Spring Cloud API Gateway shared sliding-window request
limiter. The Gateway is not yet implemented in this repository, so no live Redis consumer
or production limiter contract exists. A separate Gateway ADR must define key scope,
window/TTL, memory budget, eviction, connection limits, ACL/TLS, metrics and the
fail-open/fail-closed behavior when Redis is unavailable.

The current Profile source includes a Redis starter and endpoint properties, but
`capabilities.cache.enabled` defaults to `${CACHE_ENABLED:false}` and Redis health
defaults off. Neither a starter nor a property proves an active consumer. OPS3
does not enable that optional capability or supply Profile with the limiter's
identity; any additional Redis use requires its own approved access contract.

Do not introduce Redis StatefulSets on VM2, Sentinel processes on one VM3 host as fake HA,
or reuse Redis as a business store, Profile cache, session source, or Kafka/PostgreSQL
replacement. Choose RDB/AOF only from the limiter's durability requirement; limiter
counters are normally non-authoritative and may reset on restart. Actual Redis version,
config, memory and endpoint remain `UNKNOWN`; `6379` is `EXAMPLE / NOT VERIFIED`.

Phase 2 tests: Gateway burst produces the expected 429 behavior through shared Redis;
ACL/TLS rejects unauthorized clients; memory/eviction and connection limits alert; Redis
failure follows the approved policy; restart behavior is documented. No live mutation is
part of Phase 1.

## MinIO/S3

VM3 owns the S3-compatible API, persistent storage, TLS, admin boundary, bucket bootstrap,
IAM policies, versioning/lifecycle and encrypted off-host object backup. Bucket bootstrap ownership is still `UNKNOWN`: R4 and each service owner must choose a
pre-created least-privilege bucket/prefix contract before any Phase 2 apply. Profile's
current `ObjectStorage` path may call `makeBucket`; the owner must either remove/disable
that behavior after pre-creating the canonical bucket or explicitly approve narrowly
scoped bucket-create permission. VM2 services use
the S3 API only; the MinIO console/admin endpoint is not an application dependency.
`9000` and `9001` are `EXAMPLE / NOT VERIFIED`, not approved network endpoints.

The repository contains two local/version references: Profile Compose uses a dated MinIO
image and `infrastructure/images/minio/Dockerfile` builds a different dated source. Do
not select or upgrade a VM3 artifact until live version/license/distribution compatibility,
immutable digest and restore plan are reviewed.

For Profile, resolve bucket bootstrap separately from application access: the service may
need a pre-created bucket and least-privilege object policy rather than root/admin bucket
creation. Define per-service bucket or prefix ownership, private objects, pre-signed URL
behavior, versioning, lifecycle, checksum and deletion policy. Never log credentials or
object contents.

Phase 2 tests: designated non-production bucket upload/read/checksum/delete; private
object and pre-signed URL checks; policy denial for another service; version/lifecycle
behavior; capacity and backup-age alerts; isolated restore. Do not alter user objects or
migrate a bucket without an approved plan.

## Shared safety

VM2 source CIDRs, private DNS, TLS SANs, secret delivery/rotation, mounts and backup
configuration remain `UNKNOWN`. Ansible/systemd is the proposed VM3 owner; Argo/K8s must
not co-own these services.
