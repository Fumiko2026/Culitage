terraform {
  required_version = ">= 1.10"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.75"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.9"
    }
  }
  # 状態は S3 に置く（bucket は init のときに -backend-config で渡す。docs/deploy-aws.md）。use_lockfile で同時実行を防ぐ
  backend "s3" {
    key          = "culitage/aws.tfstate"
    region       = "ap-northeast-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = var.region
  # すべての資源にタグを付け、費用を Culitage の分だけ見られるようにする
  default_tags {
    tags = { Project = "culitage" }
  }
}

data "aws_caller_identity" "current" {}
