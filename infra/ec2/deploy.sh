#!/bin/bash
# 新しいイメージに入れ替える（CD が SSM で呼ぶ。手で呼んでもよい）。使い方：deploy.sh <イメージのタグ（コミット）>
set -euo pipefail
TAG="$1"
cd /opt/culitage
source env.sh

ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
ECR_REGISTRY="$ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"
DB_PASSWORD=$(aws ssm get-parameter --name /culitage/db-password --with-decryption --query Parameter.Value --output text --region "$AWS_REGION")

# .env はこの EC2 の中だけに置く（root だけが読める）
umask 077
cat > .env <<ENV
ECR_REGISTRY=$ECR_REGISTRY
IMAGE_TAG=$TAG
DB_PASSWORD=$DB_PASSWORD
PHOTOS_BUCKET=culitage-photos-$ACCOUNT_ID
AWS_REGION=$AWS_REGION
ENV

aws ecr get-login-password --region "$AWS_REGION" | docker login --username AWS --password-stdin "$ECR_REGISTRY"
docker compose pull
docker compose up -d --remove-orphans
docker image prune -f

# 起動を待つ（バックエンドの起動とマイグレーションに時間がかかる）
for i in $(seq 1 60); do
  if curl -fsS -o /dev/null http://localhost/login; then
    echo "デプロイしました（$TAG）"
    exit 0
  fi
  sleep 5
done
echo "起動を確かめられませんでした" >&2
docker compose logs --tail 100 >&2
exit 1
