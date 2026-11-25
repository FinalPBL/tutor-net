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

resource "aws_iam_role_policy_attachment" "ecr_read_only" {
  count      = var.enabled ? 1 : 0
  role       = aws_iam_role.k3s[0].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonEC2ContainerRegistryReadOnly"
}

resource "aws_s3_bucket" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = var.profile_s3_bucket_name
  tags   = merge(local.tags, { Name = "${local.name}-profile-objects" })
}

resource "aws_s3_bucket_public_access_block" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = aws_s3_bucket.profile[0].id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_ownership_controls" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = aws_s3_bucket.profile[0].id

  rule {
    object_ownership = "BucketOwnerEnforced"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = aws_s3_bucket.profile[0].id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_versioning" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = aws_s3_bucket.profile[0].id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "profile" {
  count  = var.enabled ? 1 : 0
  bucket = aws_s3_bucket.profile[0].id

  rule {
    id     = "profile-object-retention"
    status = "Enabled"

    filter {
      prefix = "profiles/"
    }

    abort_incomplete_multipart_upload {
      days_after_initiation = 7
    }

    noncurrent_version_expiration {
      noncurrent_days = 30
    }
  }
}

data "aws_s3_bucket" "social" {
  count  = var.enabled && var.social_content_s3_mode == "existing" ? 1 : 0
  bucket = var.social_content_s3_bucket_name
}

resource "aws_s3_bucket" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = var.social_content_s3_bucket_name
  tags   = merge(local.tags, { Name = "${local.name}-social-content-objects" })
}

resource "aws_s3_bucket_public_access_block" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = aws_s3_bucket.social[0].id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_ownership_controls" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = aws_s3_bucket.social[0].id

  rule {
    object_ownership = "BucketOwnerEnforced"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = aws_s3_bucket.social[0].id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_versioning" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = aws_s3_bucket.social[0].id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "social" {
  count  = var.enabled && var.social_content_s3_mode == "create" ? 1 : 0
  bucket = aws_s3_bucket.social[0].id

  rule {
    id     = "social-content-object-retention"
    status = "Enabled"

    filter {
      prefix = "social-content/"
    }

    abort_incomplete_multipart_upload {
      days_after_initiation = 7
    }

    noncurrent_version_expiration {
      noncurrent_days = 30
    }
  }
}

resource "aws_iam_role_policy" "profile_s3" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-profile-s3"
  role  = aws_iam_role.k3s[0].id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ProfileBucketMetadata"
        Effect   = "Allow"
        Action   = ["s3:GetBucketLocation", "s3:ListBucket"]
        Resource = aws_s3_bucket.profile[0].arn
      },
      {
        Sid      = "ProfileObjects"
        Effect   = "Allow"
        Action   = ["s3:DeleteObject", "s3:GetObject", "s3:PutObject"]
        Resource = "${aws_s3_bucket.profile[0].arn}/*"
      }
    ]
  })
}

resource "aws_iam_role_policy" "social_s3" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-social-s3"
  role  = aws_iam_role.k3s[0].id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "SocialBucketLocation"
        Effect   = "Allow"
        Action   = ["s3:GetBucketLocation"]
        Resource = var.social_content_s3_mode == "create" ? aws_s3_bucket.social[0].arn : data.aws_s3_bucket.social[0].arn
      },
      {
        Sid      = "SocialBucketList"
        Effect   = "Allow"
        Action   = ["s3:ListBucket"]
        Resource = var.social_content_s3_mode == "create" ? aws_s3_bucket.social[0].arn : data.aws_s3_bucket.social[0].arn
        Condition = {
          StringLike = { "s3:prefix" = ["social-content/", "social-content/*"] }
        }
      },
      {
        Sid      = "SocialObjects"
        Effect   = "Allow"
        Action   = ["s3:DeleteObject", "s3:GetObject", "s3:PutObject"]
        Resource = "${var.social_content_s3_mode == "create" ? aws_s3_bucket.social[0].arn : data.aws_s3_bucket.social[0].arn}/social-content/*"
      }
    ]
  })
}

resource "aws_iam_instance_profile" "k3s" {
  count = var.enabled ? 1 : 0
  name  = "${local.name}-instance"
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

  dynamic "ingress" {
    for_each = var.public_https_ingress_cidrs
    content {
      description = "Owner-approved AWS demo HTTPS source"
      from_port   = 443
      to_port     = 443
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
    http_put_response_hop_limit = 2
  }

  root_block_device {
    encrypted   = true
    volume_type = "gp3"
    volume_size = var.root_volume_size_gib
  }

  user_data = templatefile("${path.module}/user-data.sh.tftpl", {
    cluster_name   = local.name
    data_volume_id = aws_ebs_volume.data[0].id
    k3s_version    = "v1.31.5+k3s1"
  })
  tags = local.tags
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
  count = var.enabled && var.enable_backup ? 1 : 0
  name  = "${local.name}-vault"
  tags  = local.tags
}

resource "aws_iam_role" "backup" {
  count = var.enabled && var.enable_backup ? 1 : 0
  name  = "${local.name}-backup"
  assume_role_policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Principal = { Service = "backup.amazonaws.com" }, Action = "sts:AssumeRole" }]
  })
  tags = local.tags
}

resource "aws_iam_role_policy_attachment" "backup" {
  count      = var.enabled && var.enable_backup ? 1 : 0
  role       = aws_iam_role.backup[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForBackup"
}

resource "aws_iam_role_policy_attachment" "backup_restore" {
  count      = var.enabled && var.enable_backup ? 1 : 0
  role       = aws_iam_role.backup[0].name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForRestores"
}

resource "aws_backup_plan" "k3s" {
  count = var.enabled && var.enable_backup ? 1 : 0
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
  count        = var.enabled && var.enable_backup ? 1 : 0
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
