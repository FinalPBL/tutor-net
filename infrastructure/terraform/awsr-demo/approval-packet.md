# TutorNET AWSR demo — Terraform plan and cost approval packet

Status: `EXECUTION_BLOCKED_IAM_CREATE_ROLE` — the approved Sydney plan was
partially applied; the account identity lacks `iam:CreateRole` for the
approved EC2 instance profile. No EC2 workload was activated.

`terraform init -backend=false`, `terraform validate`, and an enabled
`terraform plan -refresh=true` passed with the verified Terraform v1.17.2
Windows binary. The enabled plan is saved locally as
`aws-demo-sydney-refresh.plan` and contains 24 creates, 0 changes, and 0
destroys. It does not apply anything. The provider lock file remains
authoritative.

## Execution update — 2026-11-25

The approved ECR repositories were created and the nine verified application
images were published with immutable `source-eb7ec149` tags. The regenerated
Terraform plan was applied until AWS denied `iam:CreateRole` for
`tutornet-awsr-k3s-instance`. The partial apply created the two approved
private buckets, their security controls and lifecycle rules, encrypted data
volume `vol-020fcbe237383ef67`, HTTPS-only security group
`sg-0c5c0a2cbe21ba3d7`, and the two SSM documents. No EC2 instance was
created. Terraform state records the successful resources; no cleanup was
performed because persistent resources are owner-approved and must be
preserved.

Continuation requires the authorized AWS identity to be granted narrowly
scoped IAM role creation and pass-role permissions for the approved EC2
instance profile. No workload or secret activation is safe before that role
exists.

### IAM reconciliation state

The Console-created role name is `tutornet-awsr-k3s-instance`. An EC2 dry run
also confirmed that an instance profile with that name exists, so Terraform
now expects `tutornet-awsr-k3s-instance` instead of the old
`tutornet-awsr-k3s-profile` name. The deployment principal cannot yet read
the role, attached policies, or instance profiles, and `iam:PassRole` is
explicitly denied.

After narrow IAM read/pass-role authorization and reconciliation approval,
inspect whether the two custom S3 policies are managed policies or inline
role policies. If they are inline policies, the prepared imports are:

```text
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_role.k3s[0]' tutornet-awsr-k3s-instance
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_instance_profile.k3s[0]' tutornet-awsr-k3s-instance
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_role_policy.profile_s3[0]' tutornet-awsr-k3s-instance:tutornet-awsr-k3s-profile-s3
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_role_policy.social_s3[0]' tutornet-awsr-k3s-instance:tutornet-awsr-k3s-social-s3
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_role_policy_attachment.ecr_read_only[0]' 'tutornet-awsr-k3s-instance/arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly'
terraform -chdir=infrastructure/terraform/awsr-demo import 'aws_iam_role_policy_attachment.ssm[0]' 'tutornet-awsr-k3s-instance/arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore'
```

If the custom S3 policies are customer-managed policy ARNs instead, do not
run the inline-policy imports above. Model their existing policy ARNs with
managed-policy attachment resources first, then import those attachments;
detaching or deleting the Console-created policies is prohibited here.

The role trust, instance-profile membership, managed attachments, and both
inline policy documents were subsequently read successfully. The inline
Terraform policy JSON now matches the verified Console policies without
changing permissions. The instance profile currently reports no tags, while
Terraform expects the approved TutorNET/default tags; role tags remain
unreadable because `iam:ListRoleTags` and `iam:ListInstanceProfileTags` still
return `AccessDenied` for `local-ai-agent`. The latest no-mutation plan remains
8 creates and 16 no-ops; its SHA-256 is
`C6759271EA662F5190C5D3DF1D419FF78BB8DA7449D87470F458907F8A5808BE`.

## AWS Sydney preflight evidence — 2026-11-25

Authorized profile: `default`; account `316658061951`; principal
`arn:aws:iam::316658061951:user/local-ai-agent`; region `ap-southeast-2`.
The owner-verified Free Plan state is ACTIVE with `199.999084 USD` remaining
through `2027-05-22`. No credentials or session material were printed.

| Action | Request ID | Denial context |
|---|---|---|
| `sts:GetCallerIdentity` | verified account `316658061951` | allowed |
| `ec2:DescribeVpcs` | `vpc-0ad670e003807c5f2` | default VPC, `172.31.0.0/16`, available |
| `ec2:DescribeSubnets` | `subnet-0d9518ad369cf86df` | `ap-southeast-2a`, public-IP-on-launch, 4091 addresses available |
| `ec2:DescribeRouteTables` | `rtb-04dcc59ec5dde247f` | main table routes `0.0.0.0/0` through `igw-0a192aae5ac518ce7` |
| `ec2:DescribeInstanceTypeOfferings` | `m7i-flex.large` | offered in `ap-southeast-2a` |
| `ec2:DescribeInstanceTypes` | `m7i-flex.large` | `FreeTierEligible=true`, 2 vCPU, 8192 MiB |
| `ec2:RunInstances --dry-run` | `ami-09629a07905075888` | `DryRunOperation`: request would succeed; no instance created |
| `ec2:DescribeInstances` | VPC filter | no instances |
| `ecr:DescribeRepositories` | region filter | no repositories; ECR creation/push still approval-gated |
| `s3:HeadBucket` | two proposed names | HTTP 404 for both; no buckets created |
| `s3:ListAllMyBuckets` | account-wide | explicit Organizations SCP deny; exact-bucket checks remain usable |
| `ce:GetCostAndUsage` | 2026-11-01 through 2026-11-26 | estimated current spend effectively USD 0 |
| `freetier:GetAccountPlanState` | account plan | `FREE`, `ACTIVE`, `199.999084 USD` remaining |
| `budgets:DescribeBudgets` | existing account budget | existing `0.01 USD` monthly budget, actual `0.001 USD` |

The old Singapore SCP evidence is historical and superseded for this delivery;
it is not a Sydney deployment blocker and will not be repeatedly retried.

GitHub Actions hosted pre-execution failures are classified as
`BLOCKED_BILLING / FAILED_PREEXEC` because repository workflow credits are
exhausted. They are not code failures, are not a substitute for the local
gates below, and will not be repeatedly rerun.

## Requested owner inputs

Provide these values through an uncommitted `terraform.tfvars` file or the
approved CI secret store:

- AWS region, VPC, private subnet, AMI, instance type, and optional SSH key.
- Narrow administrative CIDR, if SSH is required; otherwise leave it null.
- Approved HTTPS ingress CIDR(s), plus HTTPS and DNS egress CIDRs. The example
  uses `0.0.0.0/0` for a public demo and must be narrowed or explicitly approved.
- Profile bucket name (preserved functionality) and Social Content bucket name.
- `social_content_s3_mode`: `create` for the private Terraform-managed bucket,
  or `existing` only after confirming the existing bucket has Block Public
  Access, BucketOwnerEnforced ownership, encryption, and an approved lifecycle.
- EBS size/IOPS/throughput, backup retention, public-IP decision, tags, and an
  optional monthly budget limit.

## Consolidated resource plan

When `enabled=true`, the module plans one public-IP single-node EC2/K3s host,
one encrypted 30 GiB root volume, one encrypted 60 GiB gp3 data volume and
attachment, a security group with owner-approved HTTPS ingress and only
owner-approved HTTPS/DNS egress, an instance role/profile with SSM plus
least-privilege Profile and Social Content S3 access, two private S3 buckets,
and two optional SSM documents. AWS Backup, NAT Gateway, ALB, RDS, MSK,
Elasticsearch, and a monthly budget are not included in the low-cost default.
The bootstrap mounts the data volume at K3s local-path storage and installs
the pinned K3s version `v1.31.5+k3s1`; IMDSv2 is required with hop limit 2.
The AWSR stateful overlay defines the approved `gp3` StorageClass as a
K3s local-path provisioner backed by the attached encrypted data volume. The
instance role also receives read-only ECR access for private application image
pulls.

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

## Image preparation evidence — local only

The following images built locally from source `eb7ec149` and have immutable
local image IDs. ECR repositories do not yet exist and no image has been
pushed; publishing is part of the post-approval execution step.

| Workload | Local image ID |
|---|---|
| API Gateway | `e3a7b28d272ddae53731515abc921c348c3ab40de54343905802fa7096315079` |
| Identity | `547f791bc644b0833e48938dec2a26a9fc8f450c8ac0288e9ac57cc7efc50cbe` |
| Profile | `84a801ea53b51ed6ffa14789addce58cd293884352686361f5734fa3b73daca4` |
| Skill | `c7e7b4cd69206261fada686f6f503ccbf2cec52b854a5fee472848cff76b3e8a` |
| Marketplace | `235bf0b67f5dd9fcce7b0f414b20fa18fe76f271e7e4b8b9d63669c989f94b03` |
| Social Content | `c3211ff08ec60e69017c662a715ae0f569d3cf03a36ede1f49a4326e3e71d60b` |
| Feed | `b7197ce9497c225439c816ca1b4fd8baf713af82ef5e1c5f42ca74711a94ed29` |
| Notification | `ff1134406621e90b0a0481982c97a118949633d9b2f4751e1182df3aaeedbc60` |
| Review | `341bd659de08d6bb03609cbce634143d3b6c5ed18751343707df5023065ec671` |

## Published ECR image digests

The nine approved private repositories contain the following immutable
`source-eb7ec149` images:

| Repository | Registry digest |
|---|---|
| `api-gateway` | `sha256:e3a7b28d272ddae53731515abc921c348c3ab40de54343905802fa7096315079` |
| `identity` | `sha256:547f791bc644b0833e48938dec2a26a9fc8f450c8ac0288e9ac57cc7efc50cbe` |
| `profile` | `sha256:84a801ea53b51ed6ffa14789addce58cd293884352686361f5734fa3b73daca4` |
| `skill` | `sha256:c7e7b4cd69206261fada686f6f503ccbf2cec52b854a5fee472848cff76b3e8a` |
| `marketplace` | `sha256:235bf0b67f5dd9fcce7b0f414b20fa18fe76f271e7e4b8b9d63669c989f94b03` |
| `social-content` | `sha256:c3211ff08ec60e69017c662a715ae0f569d3cf03a36ede1f49a4326e3e71d60b` |
| `feed` | `sha256:b7197ce9497c225439c816ca1b4fd8baf713af82ef5e1c5f42ca74711a94ed29` |
| `notification` | `sha256:ff1134406621e90b0a0481982c97a118949633d9b2f4751e1182df3aaeedbc60` |
| `review` | `sha256:341bd659de08d6bb03609cbce634143d3b6c5ed18751343707df5023065ec671` |

Pulled infrastructure references are pinned locally as Postgres
`e62fbf9d3e2b49816a32c400ed2dba83e3b361e6833e624024309c35d334b412`,
PgBouncer `377dec3c0e4a66a1077ec043e16a26ed5702a6d954011a7983a1457c2e070b1d`,
Redis `3aaec283e6e593bde528077d60280ac1589887067a39273348860837c9346d7e`,
and Kafka `bitnamilegacy/kafka:3.9.0` digest
`55df55bcf7ed5980447387620afa3498eab3985a4d8c731013d82b3fa8b43bff`.

## Cost approval checkpoint

The AWS Price List API returned Sydney on-demand rates of `$0.1197/hour` for
Linux `m7i-flex.large`, `$0.096/GB-month` for gp3, and `$0.025/GB-month` for
S3 Standard. AWS VPC pricing lists `$0.005/hour` for one in-use public IPv4.
Using a scripted calculation, the 30 GiB root + 60 GiB data volumes (90 GiB
total), one public IPv4, and 1 GiB across two buckets are approximately:

| Operation window | EC2 | public IPv4 | EBS | S3 | subtotal* |
|---|---:|---:|---:|---:|---:|
| 72 hours | $8.618400 | $0.360000 | $0.852164 | $0.002466 | $9.833030 |
| 730 hours | $87.381000 | $3.650000 | $8.640000 | $0.025000 | $99.696000 |

The nine local application images occupy approximately 4.978 GiB. At the
current ECR storage rate this adds approximately `$0.0491` for 72 hours, for
an estimated initial subtotal of `$9.8821`, still below the approved `$20`
ceiling. This estimate excludes image-transfer, S3 request/transfer, CloudWatch,
SSM, taxes, and any owner-selected ingress/egress services. No NAT Gateway,
ALB, EKS, MSK, RDS, or AWS Backup charge is included. Free Plan credits and
AWS Free Tier eligibility may reduce the bill, but are not treated as a
guarantee; stop the instance when the demo is idle.

Required approval record:

```text
AWS account / region:
Terraform plan artifact or run URL:
Approved demo operating window and monthly cost ceiling:
Approved S3 mode and bucket names:
Approved HTTPS ingress CIDR(s), egress CIDR(s), and public-IP decision:
Approved ECR repositories/image-push:
Approved external runtime-secret and TLS provisioning method:
Approver / date:
```

Do not run `terraform apply` until that record exists and the SCP/IAM preflight
passes. Do not put access keys, session tokens, passwords, certificates, or JWT
signing material in this file or in Git.
