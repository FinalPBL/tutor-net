# JUST — VM2 clean-up gate

## Allowed now
- Stop obsolete `kubectl port-forward` sessions.
- Retain existing K3s backups/snapshots and verified off-VM copy.
- Leave existing temporary loopback alias in place until proper IP migration and restart test.

## Prohibited until VM3 migration + rollback approval
- Do not delete VM2 StatefulSets, Pods, Services, PVCs, PVs or storage paths.
- Do not edit Argo CD Application/`kustomization.yaml` in `dev` to remove data stack before backups and cutover.
- Do not remove `argo-cd-argocd-redis` (Argo CD internal redis).
- Do not run `kubectl delete node` or `k3s-uninstall.sh`.

## Cleanup PR sequence
1. Confirm no applications/jobs use `tutornet-infra` endpoints.
2. Inventory all PVC/PV and reclaim policies, set approved retention plan.
3. Create `task/infra-vm2-cleanup`, review ArgoCD prune impact before merging.
4. Remove only data workloads after verified cutover, monitor health; preserve old data until retention expires.
5. Retain K3s, Argo CD, Traefik, Gateway and backend services on VM2.
