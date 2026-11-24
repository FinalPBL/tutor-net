output "instance_id" { value = try(aws_instance.k3s[0].id, null) }
output "private_ip" { value = try(aws_instance.k3s[0].private_ip, null) }
output "data_volume_id" { value = try(aws_ebs_volume.data[0].id, null) }
output "backup_vault_name" { value = try(aws_backup_vault.k3s[0].name, null) }
output "start_document_name" { value = try(aws_ssm_document.start[0].name, null) }
output "stop_document_name" { value = try(aws_ssm_document.stop[0].name, null) }
output "profile_s3_bucket_name" { value = try(aws_s3_bucket.profile[0].bucket, null) }
output "profile_s3_bucket_arn" { value = try(aws_s3_bucket.profile[0].arn, null) }
output "social_content_s3_bucket_name" {
  value = var.enabled ? (var.social_content_s3_mode == "create" ? aws_s3_bucket.social[0].bucket : data.aws_s3_bucket.social[0].bucket) : null
}
output "social_content_s3_bucket_arn" {
  value = var.enabled ? (var.social_content_s3_mode == "create" ? aws_s3_bucket.social[0].arn : data.aws_s3_bucket.social[0].arn) : null
}
