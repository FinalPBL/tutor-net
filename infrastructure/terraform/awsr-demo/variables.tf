variable "enabled" {
  type        = bool
  description = "Provisioning gate. Must remain false until the owner approves an AWS plan."
  default     = false
}

variable "enable_backup" {
  type        = bool
  description = "Create AWS Backup resources. Keep false for the low-cost single-node demo unless separately approved."
  default     = false
}

variable "profile_s3_bucket_name" {
  type        = string
  description = "Owner-approved private S3 bucket name for profile objects. Required only when enabled."
  default     = null
  nullable    = true

  validation {
    condition     = var.profile_s3_bucket_name == null || can(regex("^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$", var.profile_s3_bucket_name))
    error_message = "profile_s3_bucket_name must be a lowercase S3-compatible bucket name of 3-63 characters."
  }
}

variable "social_content_s3_mode" {
  type        = string
  description = "create provisions a private bucket; existing reconciles an owner-approved private bucket without changing its controls."
  default     = "create"

  validation {
    condition     = contains(["create", "existing"], var.social_content_s3_mode)
    error_message = "social_content_s3_mode must be create or existing."
  }
}

variable "social_content_s3_bucket_name" {
  type        = string
  description = "Owner-approved private S3 bucket for social-content objects; required when enabled."
  default     = null
  nullable    = true

  validation {
    condition     = var.social_content_s3_bucket_name == null || can(regex("^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$", var.social_content_s3_bucket_name))
    error_message = "social_content_s3_bucket_name must be a lowercase S3-compatible bucket name of 3-63 characters."
  }
}

variable "aws_region" {
  type        = string
  description = "Approved AWS region; intentionally not guessed."
}

variable "vpc_id" { type = string }
variable "subnet_id" { type = string }
variable "ami_id" { type = string }
variable "instance_type" { type = string }
variable "ssh_key_name" {
  type    = string
  default = null
}

variable "admin_cidr" {
  type    = string
  default = null
}

variable "data_volume_size_gib" {
  type    = number
  default = 60
}

variable "data_volume_type" {
  type    = string
  default = "gp3"
}

variable "data_volume_iops" {
  type    = number
  default = 3000
}

variable "data_volume_throughput" {
  type    = number
  default = 125
}

variable "approved_budget_limit" {
  type    = string
  default = null
}

variable "root_volume_size_gib" {
  type        = number
  description = "Encrypted EC2 root volume size."
  default     = 30
}

variable "backup_delete_after_days" {
  type    = number
  default = 30
}

variable "enable_public_ip" {
  type    = bool
  default = false
}

variable "public_https_ingress_cidrs" {
  type        = set(string)
  description = "Owner-approved source CIDRs allowed to reach the demo HTTPS endpoint on port 443."
  default     = []
}

variable "https_egress_cidrs" {
  type        = set(string)
  description = "Owner-approved CIDRs for HTTPS egress to private endpoints or a controlled egress boundary."
  default     = []
}

variable "dns_egress_cidrs" {
  type        = set(string)
  description = "Owner-approved resolver CIDRs for DNS egress."
  default     = []
}

variable "tags" {
  type        = map(string)
  description = "Additional owner-approved tags."
  default     = {}
}

check "public_admin_access_is_not_open" {
  assert {
    condition     = var.admin_cidr == null || (var.admin_cidr != "0.0.0.0/0" && var.admin_cidr != "::/0")
    error_message = "admin_cidr must be a narrow owner-approved CIDR, never 0.0.0.0/0 or ::/0."
  }
}

check "profile_bucket_required_when_enabled" {
  assert {
    condition     = !var.enabled || try(trimspace(var.profile_s3_bucket_name), "") != ""
    error_message = "profile_s3_bucket_name is required when enabled=true."
  }
}

check "social_bucket_required_when_enabled" {
  assert {
    condition     = !var.enabled || try(trimspace(var.social_content_s3_bucket_name), "") != ""
    error_message = "social_content_s3_bucket_name is required when enabled=true."
  }
}

check "aws_demo_network_inputs_required" {
  assert {
    condition = !var.enabled || (
      var.enable_public_ip &&
      length(var.public_https_ingress_cidrs) > 0 &&
      length(var.https_egress_cidrs) > 0 &&
      length(var.dns_egress_cidrs) > 0
    )
    error_message = "An enabled AWS demo requires public IP, approved HTTPS ingress, HTTPS egress, and DNS egress CIDRs."
  }
}
