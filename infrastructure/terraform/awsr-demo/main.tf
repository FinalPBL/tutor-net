locals {
  name = "tutornet-awsr-k3s"
  tags = merge(var.tags, { Name = local.name })
}

data "aws_subnet" "selected" {
  count = var.enabled ? 1 : 0
  id    = var.subnet_id
}

resource "aws_iam_role" "k3s" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-instance"
  assume_role_policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Principal = { Service = "ec2.amazonaws.com" }, Action = "sts:AssumeRole" }]
  })
  tags = local.tags
}

resource "aws_iam_role_policy_attachment" "ssm" {
  count      = var.enabled ? 1 : 0
  role       = aws_iam_role.k3s[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "k3s" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-profile"
  role  = aws_iam_role.k3s[0].name
  tags  = local.tags
}

resource "aws_security_group" "k3s" {
  count       = var.enabled ? 1 : 0
  name        = "${local.name}-sg"
  description = "Owner-reviewed private security group for the single-node K3s demo"
  vpc_id      = var.vpc_id
  tags        = local.tags

  dynamic "ingress" {
    for_each = var.admin_cidr == null ? [] : [var.admin_cidr]
    content {
      description = "Owner-approved administrative SSH source"
      from_port   = 22
      to_port     = 22
      protocol    = "tcp"
      cidr_blocks = [ingress.value]
    }
  }

  ingress {
    description = "Private VPC node-to-node traffic"
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    self        = true
  }

  dynamic "egress" {
    for_each = var.https_egress_cidrs
    content {
      description = "Owner-approved HTTPS egress to private endpoint or controlled egress CIDR"
      from_port   = 443
      to_port     = 443
      protocol    = "tcp"
      cidr_blocks = [egress.value]
    }
  }

  dynamic "egress" {
    for_each = var.dns_egress_cidrs
    content {
      description = "Owner-approved DNS resolver egress"
      from_port   = 53
      to_port     = 53
      protocol    = "udp"
      cidr_blocks = [egress.value]
    }
  }

  dynamic "egress" {
    for_each = var.dns_egress_cidrs
    content {
      description = "Owner-approved DNS resolver egress"
      from_port   = 53
      to_port     = 53
      protocol    = "tcp"
      cidr_blocks = [egress.value]
    }
  }
}

resource "aws_instance" "k3s" {
  count                       = var.enabled ? 1 : 0
  ami                         = var.ami_id
  instance_type               = var.instance_type
  subnet_id                   = var.subnet_id
  vpc_security_group_ids      = [aws_security_group.k3s[0].id]
  key_name                    = var.ssh_key_name
  iam_instance_profile        = aws_iam_instance_profile.k3s[0].name
  associate_public_ip_address = var.enable_public_ip

  metadata_options {
    http_endpoint               = "enabled"
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }

  root_block_device {
    encrypted   = true
    volume_type = "gp3"
    volume_size = 30
  }

  user_data = templatefile("${path.module}/user-data.sh.tftpl", { cluster_name = local.name })
  tags      = local.tags
}

resource "aws_ebs_volume" "data" {
  count             = var.enabled ? 1 : 0
  availability_zone = data.aws_subnet.selected[0].availability_zone
  size              = var.data_volume_size_gib
  type              = var.data_volume_type
  iops              = var.data_volume_iops
  throughput        = var.data_volume_throughput
  encrypted         = true
  tags              = merge(local.tags, { Name = "${local.name}-data" })
}

resource "aws_volume_attachment" "data" {
  count       = var.enabled ? 1 : 0
  device_name = "/dev/sdf"
  volume_id   = aws_ebs_volume.data[0].id
  instance_id = aws_instance.k3s[0].id
}

resource "aws_backup_vault" "k3s" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-vault"
  tags  = local.tags
}

resource "aws_iam_role" "backup" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-backup"
  assume_role_policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Principal = { Service = "backup.amazonaws.com" }, Action = "sts:AssumeRole" }]
  })
  tags = local.tags
}

resource "aws_iam_role_policy_attachment" "backup" {
  count      = var.enabled ? 1 : 0
  role       = aws_iam_role.backup[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForBackup"
}

resource "aws_iam_role_policy_attachment" "backup_restore" {
  count      = var.enabled ? 1 : 0
  role       = aws_iam_role.backup[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForRestores"
}

resource "aws_backup_plan" "k3s" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-daily"
  rule {
    rule_name         = "daily-ebs"
    target_vault_name = aws_backup_vault.k3s[0].name
    schedule          = "cron(0 3 * * ? *)"
    lifecycle { delete_after = var.backup_delete_after_days }
  }
  tags = local.tags
}

resource "aws_backup_selection" "data" {
  count        = var.enabled ? 1 : 0
  iam_role_arn = aws_iam_role.backup[0].arn
  name         = "${local.name}-data"
  plan_id      = aws_backup_plan.k3s[0].id
  resources    = [aws_ebs_volume.data[0].arn]
}

resource "aws_budgets_budget" "monthly" {
  count        = var.enabled && var.approved_budget_limit != null ? 1 : 0
  name         = "${local.name}-monthly"
  budget_type  = "COST"
  limit_amount = var.approved_budget_limit
  limit_unit   = "USD"
  time_unit    = "MONTHLY"
  cost_types {
    include_credit             = false
    include_discount           = true
    include_other_subscription = true
    include_recurring          = true
    include_refund             = false
    include_subscription       = true
    include_support            = true
    include_tax                = true
    include_upfront            = true
    use_blended                = false
  }
  tags = local.tags
}

resource "aws_ssm_document" "start" {
  count         = var.enabled ? 1 : 0
  name          = "${local.name}-start-k3s"
  document_type = "Command"
  content       = jsonencode({ schemaVersion = "2.2", description = "Owner-triggered K3s start validation", mainSteps = [{ action = "aws:runShellScript", name = "validate", inputs = { runCommand = ["systemctl start k3s", "systemctl is-active --quiet k3s"] } }] })
  tags          = local.tags
}

resource "aws_ssm_document" "stop" {
  count         = var.enabled ? 1 : 0
  name          = "${local.name}-stop-k3s"
  document_type = "Command"
  content       = jsonencode({ schemaVersion = "2.2", description = "Owner-triggered graceful K3s stop", mainSteps = [{ action = "aws:runShellScript", name = "stop", inputs = { runCommand = ["systemctl stop k3s"] } }] })
  tags          = local.tags
}
