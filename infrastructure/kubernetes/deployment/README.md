# Manual AWS staging deployment

`.github/workflows/staging-deploy.yml` is the only supported entry point. It is
manual, accepts dispatches from `dev` only, and updates exactly one existing
Deployment in `tutornet-staging`: Identity, Profile, Skill, or Marketplace.
The workflow does not apply manifests, change replica counts, touch data
resources, or deploy the prepared Gateway. It changes only the selected
Deployment's container image to an owner-approved GHCR digest.

The current committed `awsr-demo/apps/workloads.yaml` keeps all four candidate
Deployments at `replicas: 0` with `IMAGE_NOT_BUILT` markers. This workflow
intentionally refuses zero-replica targets and does not activate or scale them.
A separately reviewed and authorized workload activation, including a real
published image and ready runtime configuration, is required before dispatch
can succeed.

The workflow obtains temporary AWS credentials through GitHub OIDC. It opens
the private K3s API only on runner loopback port `16443`, forwarded through
`AWS-StartPortForwardingSession` to port `6443` on the approved managed EC2
instance. No Kubernetes API address is made public. The staging kubeconfig must
name `https://127.0.0.1:16443` as the selected cluster endpoint. The GHCR image
is pulled by digest before AWS credentials are requested. A failed or unhealthy
rollout triggers a bounded `kubectl rollout undo`; run logs and rollback
results are uploaded as a 30-day workflow artifact.

## One-time owner configuration

Complete these items before dispatching the workflow. No AWS or GitHub settings
are created by this source change.

1. Create the GitHub Environment named `staging-deploy`. Restrict deployments
   to branch `dev`, require approval from the staging owner team, and enable
   **Prevent self-review**. Do not configure the enable sentinel until these
   protection rules are active. The job cannot access Environment secrets until
   GitHub's protection rules pass.
2. In that Environment, create variable `STAGING_AWS_ROLE_ARN` with the full
   role ARN, `STAGING_AWS_ACCOUNT_ID` with its 12-digit account ID,
   `STAGING_AWS_REGION`, and `STAGING_SSM_TARGET` with the approved EC2 managed
   instance ID. Create secret `STAGING_DEPLOYMENT_ENABLED` with the exact value
   `enable-staging-deploy` only after step 1 is verified.
3. Create the four Environment variables
   `STAGING_APPROVED_IDENTITY_DIGEST`, `STAGING_APPROVED_PROFILE_DIGEST`,
   `STAGING_APPROVED_SKILL_DIGEST`, and
   `STAGING_APPROVED_MARKETPLACE_DIGEST`. Set each to the reviewed
   `sha256:<64 lowercase hex>` manifest digest for the matching package at
   `ghcr.io/finalpbl/tutor-net/<service>`. A dispatch must provide the same
   digest; a missing or different value fails before AWS credentials are
   requested. Grant this repository's `GITHUB_TOKEN` read access to those GHCR
   packages if they are private.
4. Create secret `STAGING_KUBECONFIG_B64` containing base64 of a kubeconfig
   whose current context points only to `https://127.0.0.1:16443` and whose
   CA validates the K3s API server certificate (use `tls-server-name` if the
   server certificate identifies the private host name). Its identity must be
   restricted by Kubernetes RBAC to `get`, `patch`, and `watch` on the four
   named Deployments only in `tutornet-staging`, and no other namespace or
   resource. Use a short-lived client credential whose lifetime covers
   Environment approval and the rollout, and rotate this secret for each
   deployment; K3s does not exchange GitHub OIDC tokens for Kubernetes
   credentials by default. Never store a cluster-admin kubeconfig here.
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
6. Confirm GHCR pull access from the K3s node is already configured for the
   selected package. This workflow does not create image pull secrets or change
   node credentials.

The workflow uses a pinned AWS credentials action and `kubectl` v1.31.5 (the
version aligned with the repository's K3s source configuration). The runner
verifies the `kubectl` checksum and AWS signature for the Session Manager
plugin before installing either client.

## Dispatch and evidence

After the source is reviewed and present on `dev`, use Actions → **AWS staging
deployment**, select one service, and enter the already approved package digest.
GitHub Environment approval is required before the job can read its deployment
configuration. Evidence includes the selected source SHA, approved image,
previous image, SSM session log, rollout result, and rollback command/status
when rollback is needed. This workflow has not been run against AWS or a live
cluster by adding this source.
