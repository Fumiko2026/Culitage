#!/bin/bash
# DB のバックアップを S3 に置く。使い方：backup.sh daily（毎日。30 日で消える）／ backup.sh final（消す前。消えない）
set -euo pipefail
KIND="${1:-daily}"
cd /opt/culitage
source env.sh
FILE="culitage-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
docker compose exec -T postgres pg_dump -U culitage -d culitage | gzip > "/tmp/$FILE"
aws s3 cp "/tmp/$FILE" "s3://$BACKUPS_BUCKET/db/$KIND/$FILE" --region "$AWS_REGION"
rm -f "/tmp/$FILE"
echo "バックアップしました：s3://$BACKUPS_BUCKET/db/$KIND/$FILE"
