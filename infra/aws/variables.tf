variable "region" {
  type    = string
  default = "ap-northeast-1"
}

variable "instance_type" {
  description = "EC2 のタイプ（ARM）。メモリが足りなければ t4g.medium にする"
  type        = string
  default     = "t4g.small"
}

variable "alert_email" {
  description = "予算の通知を送るメールアドレス。terraform.tfvars（コミットしない）か -var で渡す"
  type        = string
  sensitive   = true
}

variable "monthly_budget_usd" {
  description = "予算の通知の金額（月、ドル）。2026-12-16 決定"
  type        = number
  default     = 10
}

variable "github_oidc_subject_prefix" {
  description = <<-EOT
    GitHub の OIDC の sub の頭（信頼するリポジトリ）。このリポジトリは、変わらない番号つきの形（immutable subject）を使う。
    確かめ方：gh api repos/Fumiko2026/Culitage/actions/oidc/customization/sub の sub_claim_prefix
  EOT
  type        = string
  default     = "repo:Fumiko2026@347775838/Culitage@1497723288"
}

variable "create_github_oidc_provider" {
  description = "GitHub の OIDC プロバイダーを作るか。アカウントにすでにあれば（ほかのアプリで作った）false にする"
  type        = bool
  default     = true
}
