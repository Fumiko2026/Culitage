output "url" {
  description = "公開の URL"
  value       = "https://${aws_cloudfront_distribution.app.domain_name}"
}

output "instance_id" {
  value = aws_instance.app.id
}

output "ecr_repositories" {
  value = { for k, r in aws_ecr_repository.app : k => r.repository_url }
}

output "photos_bucket" {
  value = aws_s3_bucket.photos.bucket
}

output "backups_bucket" {
  value = aws_s3_bucket.backups.bucket
}

output "github_deploy_role_arn" {
  description = "GitHub の Variables（AWS_DEPLOY_ROLE_ARN）に入れる"
  value       = aws_iam_role.deploy.arn
}
