# AWSR demo Terraform source

This module is design/source only for the future single-node AWS K3s demo.
`enabled` defaults to `false`; no AWS resource should be applied from this
branch. AWSR-09 owns the final module review and provisioning plan.

The source covers EC2 On-Demand, encrypted EBS, IAM/SSM, private security-group
defaults, AWS Backup vault/plan/selection, an optional monthly budget, and
owner-triggered SSM start/stop documents. It deliberately does not create
public ingress by default and rejects `0.0.0.0/0` administrative access.

It also defines the private profile-object S3 bucket. Terraform enables Block
Public Access, BucketOwnerEnforced ownership, SSE-S3, versioning, and bounded
cleanup of noncurrent `profiles/` versions and incomplete multipart uploads.
The K3s instance role receives only bucket metadata and object operations:
`GetBucketLocation`, `ListBucket`, `GetObject`, `PutObject`, and `DeleteObject`.
Bucket creation is excluded; AWS runs the application with
`S3_CREATE_BUCKET=false` and the SDK uses the instance-role default credential
chain. No static AWS keys are placed in source or Kubernetes manifests.

Social Content uses the same credential chain and is explicit: set
`social_content_s3_mode=create` to provision a second private bucket, or set it
to `existing` only after reconciling an owner-approved private bucket. The
instance role is restricted to the `social-content/` prefix in that bucket.
The AWSR activation overlay supplies both bucket names only after owner inputs
replace its fail-closed placeholders.

The security group has no default Internet egress. An owner-approved plan must
provide private endpoint or controlled-egress CIDRs through
`https_egress_cidrs` and resolver CIDRs through `dns_egress_cidrs`; these create
only TCP/443 and TCP/UDP 53 rules. The credential-free user-data does not
install K3s or pull images, so no broad bootstrap egress is justified by this
source. EC2 metadata requires IMDSv2 session tokens.

Before any future plan/apply, an owner must supply and review the region, VPC,
subnet, AMI, instance size, profile S3 bucket name, admin CIDR, EBS sizing/IOPS,
backup retention, budget limit and public-IP decision. The module has not been
planned or applied against AWS in this workspace. Local formatting and
Terraform validation are source checks only; they do not create resources or
establish AWS-account readiness.

See `approval-packet.md` for the single consolidated plan, required inputs and
cost approval record.
