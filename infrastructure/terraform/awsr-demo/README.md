# AWSR demo Terraform source

This module is design/source only for the future single-node AWS K3s demo.
`enabled` defaults to `false`; no AWS resource should be applied from this
branch. AWSR-09 owns the final module review and provisioning plan.

The source covers EC2 On-Demand, encrypted EBS, IAM/SSM, private security-group
defaults, AWS Backup vault/plan/selection, an optional monthly budget, and
owner-triggered SSM start/stop documents. It deliberately does not create
public ingress by default and rejects `0.0.0.0/0` administrative access.

The security group has no default Internet egress. An owner-approved plan must
provide private endpoint or controlled-egress CIDRs through
`https_egress_cidrs` and resolver CIDRs through `dns_egress_cidrs`; these create
only TCP/443 and TCP/UDP 53 rules. The credential-free user-data does not
install K3s or pull images, so no broad bootstrap egress is justified by this
source. EC2 metadata requires IMDSv2 session tokens.

The security group has no default Internet egress. An owner-approved plan must
provide private endpoint or controlled-egress CIDRs through
`https_egress_cidrs` and resolver CIDRs through `dns_egress_cidrs`; these create
only TCP/443 and TCP/UDP 53 rules. The credential-free user-data does not
install K3s or pull images, so no broad bootstrap egress is justified by this
source. EC2 metadata requires IMDSv2 session tokens.

Before any future plan/apply, an owner must supply and review the region, VPC,
subnet, AMI, instance size, admin CIDR, EBS sizing/IOPS, backup retention,
budget limit and public-IP decision. The module has not been initialized,
planned, validated against AWS, or applied in this workspace.
