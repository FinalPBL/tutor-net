# TutorNET AWSR demo — Terraform plan and cost approval packet

Status: `BLOCKED_AUTHORIZATION` — source is ready for an owner-reviewed plan,
but this workspace cannot obtain a Terraform plan or deploy because the active
AWS principal is denied by an Organizations SCP for the required discovery
APIs. No AWS resource has been created by this branch.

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
