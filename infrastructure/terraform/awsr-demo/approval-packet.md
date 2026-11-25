# TutorNET AWSR demo — Terraform plan and cost approval packet

Status: `BLOCKED_AUTHORIZATION` — source is ready for an owner-reviewed plan,
but this workspace cannot obtain an enabled Terraform plan or deploy because the
active AWS principal is denied by an Organizations SCP for the required discovery
APIs. No AWS resource has been created by this branch.

The only executable Terraform plan completed here is the fail-closed
`enabled=false` plan: no changes. `terraform init -backend=false` and
`terraform validate` passed with the verified Terraform v1.17.2 Windows binary;
the provider lock file remains authoritative. This is a source gate, not an AWS
deployment plan.

## AWS preflight evidence — 2026-11-25

Authorized profile: `default`; account `316658061951`; principal
`arn:aws:iam::316658061951:user/local-ai-agent`; region `ap-southeast-1`.
Read-only discovery calls returned explicit Organizations SCP denies. No
mutation was attempted, and no credentials or session material were printed.

| Action | Request ID | Denial context |
|---|---|---|
| `ec2:DescribeVpcs` | `500a07f3-2280-4a5b-9037-0ae9108c5a07` | explicit deny in `arn:aws:organizations::655591525836:policy/o-5oxsr1afag/service_control_policy/p-zsnkjw5m` |
| `ec2:DescribeSubnets` | `f0c6abe0-bd0a-4b2c-be11-b52c88ce1d7a` | same SCP explicit deny |
| `ec2:DescribeInstances` | `51f8834a-01fc-46ad-9712-cc363ea601a0` | same SCP explicit deny |
| `s3:ListAllMyBuckets` | `3MYM6GRBN6ZN7BNN` | same SCP explicit deny |
| `kafka:ListClustersV2` | `309bfabc-083c-46ec-bd14-8425340130ca` | same SCP explicit deny on `arn:aws:kafka:ap-southeast-1:316658061951:/api/v2/clusters` |

The next action is an owner/organization-level authorization change or an
approved alternate account/role. Do not bypass the SCP or repeatedly rerun
hosted workflows.

## Requested owner inputs

Provide these values through an uncommitted `terraform.tfvars` file or the
approved CI secret store:

- AWS region, VPC, private subnet, AMI, instance type, and optional SSH key.
- Narrow administrative CIDR, if SSH is required; otherwise leave it null.
- Approved HTTPS and DNS egress CIDRs or private endpoint routing.
- Profile bucket name (preserved functionality) and Social Content bucket name.
- `social_content_s3_mode`: `create` for the private Terraform-managed bucket,
  or `existing` only after confirming the existing bucket has Block Public
  Access, BucketOwnerEnforced ownership, encryption, and an approved lifecycle.
- EBS size/IOPS/throughput, backup retention, public-IP decision, tags, and an
  optional monthly budget limit.

## Consolidated resource plan

When `enabled=true`, the module plans one private single-node EC2/K3s host,
one encrypted data EBS volume and attachment, a private security group with no
default egress, an instance role/profile with SSM plus least-privilege Profile
and Social Content S3 access, an AWS Backup vault/plan/selection, and an
optional monthly budget. The module does not create public ingress.

The Profile bucket remains separately managed. Social Content is either created
with the same private controls or referenced as an owner-approved existing
bucket; its IAM policy is restricted to the `social-content/*` prefix.

Kubernetes activation is a separate, explicit overlay. It requires pinned image
digests and owner-created database, JWT, Redis TLS, Kafka SCRAM/TLS, service
runtime, and Marketplace↔Skill gRPC mTLS secrets. The dormant base keeps all
replicas at zero and does not activate MinIO as a substitute for S3.

The Kafka contract is also explicit: `kafka-runtime` supplies the broker
client/controller credentials, `admin-principal`, cluster ID, and PKCS#12
passwords; `kafka-provisioning` supplies the admin credentials plus one
password for each service user named by `kafka-acl-provisioner`. Each activated
Kafka service runtime must inject `KAFKA_SASL_JAAS_CONFIG` and the truststore
password. The provisioner creates the required topics and grants only the
listed producer/consumer topic and group ACLs.

## Cost approval

Approve the plan only after the owner supplies the values above and reviews the
actual `terraform plan` output in the target account and region. Expected cost
drivers are the EC2 instance, 30 GiB encrypted root EBS, approved data EBS,
backup storage, S3 storage/requests, CloudWatch/SSM usage, and any NAT Gateway,
public IPv4, or controlled egress selected outside this module. This packet
does not invent prices; AWS Pricing Calculator or the account bill estimator
must supply the region-specific estimate.

Required approval record:

```text
AWS account / region:
Terraform plan artifact or run URL:
Approved resource and monthly cost ceiling:
Approved S3 mode and bucket names:
Approved egress and public-IP decision:
Approver / date:
```

Do not run `terraform apply` until that record exists and the SCP/IAM preflight
passes. Do not put access keys, session tokens, passwords, certificates, or JWT
signing material in this file or in Git.
