# Manual AWS staging deployment

`.github/workflows/staging-deploy.yml` is the only supported entry point. It is
manual, accepts dispatches from `dev` only, and updates exactly one existing
Deployment from this explicit allowlist:

| Dispatch choice | Namespace | Deployment/container | Fixed ECR repository suffix |
| --- | --- | --- | --- |
| `scheduling-service` | `tutornet-staging` | `scheduling-service` / `scheduling-service` | `scheduling` |
| `subscription-service` | `tutornet-staging` | `subscription-service` / `subscription-service` | `subscription` |
| `social-graph-service` | `tutornet-staging` | `social-graph-service` / `social-graph-service` | `social-graph` |
| `identity-service` | `tutornet-staging` | `identity-service` / `identity-service` | `identity` |
| `feed-service` | `tutornet-staging` | `feed-service` / `feed-service` | `feed` |
| `social-content-service` | `tutornet-staging` | `social-content-service` / `social-content-service` | `social-content` |
| `profile-service` | `tutornet-staging` | `profile-service` / `profile-service` | `profile` |
| `skill-service` | `tutornet-staging` | `skill-service` / `skill-service` | `skill` |
| `api-gateway` | `tutornet-gateway` | `api-gateway` / `gateway` | `api-gateway` |
| `web` | `tutornet-gateway` | `web` / `web` | `web` |

Every other dispatch value is rejected. The repository prefix and registry
account (`316658061951.dkr.ecr.ap-southeast-2.amazonaws.com/tutornet/aws-demo/`)
are fixed in source and are not dispatch inputs. The broader 13-service plus
2-Gateway/Web staging inventory is not an authorization list; only the ten
tuples above are eligible for this workflow. A target that is absent, deleting,
paused, or has zero desired replicas fails closed. The workflow does not apply
manifests, change replica counts, touch data resources, or reconcile a full
release composition. It changes only the selected Deployment's container image
to that target's owner-approved ECR digest.

The committed scheduling/subscription and social-graph candidate Deployments
remain at `replicas: 0` with `IMAGE_READY_CONFIG_PENDING` markers. This workflow
intentionally refuses zero-replica targets and does not activate or scale them.
Separately reviewed and authorized workload activation, runtime configuration,
and capacity approval are required before dispatch can succeed. Allowlist
membership alone does not authorize a write: the live Deployment must exist,
have at least one desired replica, and use a digest-pinned image from the exact
selected ECR repository. GHCR placeholders and other image references fail the
initial image precondition. No manifests or inventory are changed by this
workflow.

The workflow obtains temporary AWS credentials through GitHub OIDC. It opens
the private K3s API only on runner loopback port `16443`, forwarded through
`AWS-StartPortForwardingSession` to port `6443` on the approved managed EC2
instance. No Kubernetes API address is made public. The staging kubeconfig must
name `https://127.0.0.1:16443` as the selected cluster endpoint. The ECR image
is pulled by digest using the short-lived OIDC role before any SSM session is
opened.

## Image update and recovery

The runner reads one Deployment snapshot. It refuses paused, deleting or
zero-replica workloads, an unchanged image, or a previous image without a
digest in the selected ECR repository. A JSON Patch tests the Deployment UID,
generation, replica count, container name at its index and current image
before replacing only that image. The response must confirm the expected
image and exactly one generation increment.

The runner polls the named Deployment for up to 180 seconds per rollout.
The controller must observe the exact generation and the total, updated,
ready and available replica counts must all match the desired count. This
checks Deployment state only. Pod image IDs and application health remain
separate live verification gates.

On timeout or a reported progress deadline failure, the runner attempts one
image-only reverse patch guarded by the confirmed update response. It never
adopts a newer generation or restores a whole revision. Drift, an unreadable
Deployment or an ambiguous write stops automation and requires owner
reconciliation. A rollback counts as completed only after the previous
image passes the same checks. The original deployment job still fails.

## One-time owner configuration

Complete these items before dispatching the workflow. No AWS or GitHub settings
are created by this source change.

1. Create the GitHub Environment named `staging-deploy`. Restrict deployments
   to branch `dev`, require approval from the staging owner team, and enable
   **Prevent self-review**. Do not configure the enable sentinel until these
   protection rules are active. The job cannot access Environment secrets until
   GitHub's protection rules pass.
2. In that Environment, create variable `STAGING_AWS_ROLE_ARN` with the full
   role ARN, `STAGING_AWS_ACCOUNT_ID` as `316658061951`, and
   `STAGING_AWS_REGION` as `ap-southeast-2`. Set `STAGING_SSM_TARGET` to the
   approved EC2 managed instance ID. Create secret `STAGING_DEPLOYMENT_ENABLED`
   with the exact value
   `enable-staging-deploy` only after step 1 is verified.
3. Create one Environment variable per eligible tuple:
   `STAGING_APPROVED_SCHEDULING_DIGEST`,
   `STAGING_APPROVED_SUBSCRIPTION_DIGEST`,
   `STAGING_APPROVED_SOCIAL_GRAPH_DIGEST`,
   `STAGING_APPROVED_IDENTITY_DIGEST`, `STAGING_APPROVED_FEED_DIGEST`,
   `STAGING_APPROVED_SOCIAL_CONTENT_DIGEST`, `STAGING_APPROVED_PROFILE_DIGEST`,
   `STAGING_APPROVED_SKILL_DIGEST`, `STAGING_APPROVED_API_GATEWAY_DIGEST`, and
   `STAGING_APPROVED_WEB_DIGEST`. Set each to the separately reviewed
   `sha256:<64 lowercase hex>` digest for its exact tuple above. A dispatch must
   provide the same digest; missing or different values fail before AWS
   credentials are requested. The OIDC role needs read-only ECR access:
   `ecr:GetAuthorizationToken` on `*` and
   `ecr:BatchCheckLayerAvailability`, `ecr:BatchGetImage`, and
   `ecr:GetDownloadUrlForLayer` only on the ten eligible repository ARNs. Do
   not grant ECR push or repository-management permissions.
4. Create secret `STAGING_KUBECONFIG_B64` containing base64 of a kubeconfig
   whose current context points only to `https://127.0.0.1:16443` and whose
   CA validates the K3s API server certificate (use `tls-server-name` if the
   server certificate identifies the private host name). Its identity must be
   restricted by Kubernetes RBAC to `get` and `patch` on only the eight named
   Deployments in `tutornet-staging` and `api-gateway` plus `web` in
   `tutornet-gateway`, with exact `resourceNames` and no other namespace or
   resource. The runner also checks `kubectl auth can-i` for the selected
   Deployment and namespace before reading or patching it. Apply any required
   RBAC or OIDC/ECR policy updates through their separately reviewed owner
   process; this source change performs no such writes. Use a short-lived client
   credential whose lifetime covers Environment approval and the rollout, and
   rotate this secret for each deployment; K3s does not exchange GitHub OIDC
   tokens for Kubernetes credentials by default. Never store a cluster-admin
   kubeconfig here.
5. In AWS, an administrator must configure the GitHub OIDC provider and the
   role trust for repository `FinalPBL/tutor-net`, audience
   `sts.amazonaws.com`, and the Environment subject
   `repo:FinalPBL/tutor-net:environment:staging-deploy` (unless the repository
   has opted into immutable subject claims, in which case use the exact subject
   GitHub issues for this repository). The Environment's allowed-deployment
   branch rule separately restricts use to `dev`; the workflow also rejects any
   other ref. Attach a least-privilege session policy with `ssm:StartSession`
   scoped to only the approved EC2 instance and
   `arn:aws:ssm:<region>::document/AWS-StartPortForwardingSession`. Include
   `ssm:GetDocument` for that document and `ssm:ListDocuments` as required by
   Session Manager, plus `ssm:TerminateSession`, `ssm:ResumeSession`, and
   `ssmmessages:OpenDataChannel` scoped to sessions owned by this role. Use the
   AWS Session Manager end-user policy examples to scope session resource ARNs
   and account/region as narrowly as supported; do not grant shell documents,
   `ssm:SendCommand`, or general instance access. The managed node needs its
   existing SSM Agent and network access to the K3s loopback API. Do not add
   public inbound access to port `6443`. Confirm the target uses SSM Agent
   2.3.672.0 or later and that the caller can establish port-forward sessions.
6. Confirm ECR pull access from the K3s node is already configured for the
   selected package. This workflow does not create image pull secrets or change
   node credentials.

The workflow uses a pinned AWS credentials action and `kubectl` v1.35.10,
within one minor version of the staging cluster's Kubernetes v1.35.10 API
server. The runner verifies the upstream release's pinned SHA-256 checksum and
the AWS signature for the Session Manager plugin before installing either
client.

## Dispatch and evidence

After the source is reviewed and present on `dev`, use Actions → **AWS staging
deployment**, select one service, and enter the already approved package digest.
GitHub Environment approval is required before the job can read its deployment
configuration. Evidence includes the selected source SHA, approved image,
previous image, Deployment UID and generations, SSM session log, rollout
result and any rollback outcome. The workflow retains these artifacts for
30 days. An unconfirmed patch may have taken effect. Check the current state
before any further action. This source has not been run against AWS or a
live cluster.
