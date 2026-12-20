# 写真（非公開。署名付き URL だけで見られる）と、DB のバックアップ・デプロイのファイル
locals {
  account_id = data.aws_caller_identity.current.account_id
}

resource "aws_s3_bucket" "photos" {
  bucket = "culitage-photos-${local.account_id}"
  # 環境を消しても写真は残す（docs/deploy-aws.md の 4 章）。消すときは、この行を外してから
  lifecycle {
    prevent_destroy = true
  }
}

resource "aws_s3_bucket_public_access_block" "photos" {
  bucket                  = aws_s3_bucket.photos.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# ブラウザから署名付き POST で直接アップロードし、署名付き GET で見るため
resource "aws_s3_bucket_cors_configuration" "photos" {
  bucket = aws_s3_bucket.photos.id
  cors_rule {
    allowed_methods = ["POST", "GET"]
    allowed_origins = ["https://${aws_cloudfront_distribution.app.domain_name}"]
    allowed_headers = ["*"]
    max_age_seconds = 3000
  }
}

resource "aws_s3_bucket" "backups" {
  bucket = "culitage-backups-${local.account_id}"
  lifecycle {
    prevent_destroy = true
  }
}

resource "aws_s3_bucket_public_access_block" "backups" {
  bucket                  = aws_s3_bucket.backups.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# DB の毎日のバックアップは 30 日で消す（料金を抑える）。消す前の最後のバックアップは final/ に置き、消さない
resource "aws_s3_bucket_lifecycle_configuration" "backups" {
  bucket = aws_s3_bucket.backups.id
  rule {
    id     = "daily-backups"
    status = "Enabled"
    filter {
      prefix = "db/daily/"
    }
    expiration {
      days = 30
    }
  }
}

# コンテナのイメージ。古いものは 5 つだけ残す
resource "aws_ecr_repository" "app" {
  for_each             = toset(["backend", "frontend"])
  name                 = "culitage/${each.key}"
  image_tag_mutability = "MUTABLE"
  force_delete         = true
}

resource "aws_ecr_lifecycle_policy" "app" {
  for_each   = aws_ecr_repository.app
  repository = each.value.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "keep last 5 images"
      selection    = { tagStatus = "any", countType = "imageCountMoreThan", countNumber = 5 }
      action       = { type = "expire" }
    }]
  })
}

# DB のパスワード。SSM Parameter Store（暗号化）に置き、EC2 の起動のときに読む。リポジトリには書かない
resource "random_password" "db" {
  length  = 32
  special = false
}

resource "aws_ssm_parameter" "db_password" {
  name  = "/culitage/db-password"
  type  = "SecureString"
  value = random_password.db.result
}
