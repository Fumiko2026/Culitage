#!/bin/bash
# EC2 を初めて起動したときの準備（Terraform の templatefile で値が入る）。
# Docker と Docker Compose を入れ、DB の毎日のバックアップを設定する。アプリの起動は deploy.sh（CD から呼ぶ）
set -euo pipefail

dnf install -y docker
systemctl enable --now docker

# Docker Compose（Amazon Linux 2023 のパッケージにないので、公式のリリースから入れる。版は固定する）
COMPOSE_VERSION=v5.8.1
mkdir -p /usr/local/lib/docker/cli-plugins
curl -fsSL "https://github.com/docker/compose/releases/download/$COMPOSE_VERSION/docker-compose-linux-aarch64" \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
chmod +x /usr/local/lib/docker/cli-plugins/docker-compose

mkdir -p /opt/culitage
cat > /opt/culitage/env.sh <<ENV
BACKUPS_BUCKET=${backups_bucket}
AWS_REGION=${region}
ENV

# DB の毎日のバックアップ（午前 4 時、日本時間）。backup.sh は、デプロイのときに S3 から置かれる
cat > /etc/systemd/system/culitage-backup.service <<'UNIT'
[Unit]
Description=Culitage DB backup to S3
[Service]
Type=oneshot
ExecStart=/bin/bash /opt/culitage/backup.sh daily
UNIT
cat > /etc/systemd/system/culitage-backup.timer <<'UNIT'
[Unit]
Description=Culitage DB backup (daily)
[Timer]
OnCalendar=*-*-* 19:00:00 UTC
Persistent=true
[Install]
WantedBy=timers.target
UNIT
systemctl daemon-reload
systemctl enable --now culitage-backup.timer
