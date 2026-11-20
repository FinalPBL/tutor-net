variable "enabled" {
  type        = bool
  description = "Provisioning gate. Must remain false until the owner approves an AWS plan."
  default     = false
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
  default = 100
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

variable "backup_delete_after_days" {
  type    = number
  default = 30
}

variable "enable_public_ip" {
  type    = bool
  default = false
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
