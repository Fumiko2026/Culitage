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

variable "github_repository" {
  description = "デプロイする GitHub のリポジトリ（OIDC で信頼する相手）"
  type        = string
  default     = "Fumiko2026/Culitage"
}

variable "create_github_oidc_provider" {
  description = "GitHub の OIDC プロバイダーを作るか。アカウントにすでにあれば（ほかのアプリで作った）false にする"
  type        = bool
  default     = true
}
