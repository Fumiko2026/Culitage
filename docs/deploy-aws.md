# AWS へのデプロイ（設計）

Phase 8 のデプロイの構成と費用、止め方・作り直し方。[development-plan.md](development-plan.md) の Phase 8 と、[requirements.md](requirements.md) の 8 章をもとにした。

> この文書は設計（2026-12-16 決定）。Terraform のコードと実際の手順は、次の PR で足す。AWS に何かを作る前に、必ずユーザーの了承を取る（お金がかかるため）。

## 1. 決めたこと（2026-12-16）

| 項目 | 決定 |
|---|---|
| 構成 | **EC2 1 台にまとめる**（2 章）。ECS＋ALB＋RDS（RaiseChat で考えた形）、EC2＋RDS と比べて決めた（3 章） |
| アカウント | いま使っている AWS アカウント（ほかのアプリと同じ）。Culitage の資源には、すべてタグ `Project=culitage` を付け、費用を分けて見られるようにする |
| リージョン | 東京（ap-northeast-1） |
| 予算の通知 | **月 10 ドル**（AWS Budgets）。超えそうになったらメールで知らせる。EC2 を 1 か月ずっと動かすと約 21 ドルなので、**動かしっぱなしに気づくための金額**として決めた |
| 環境の作り方 | Terraform（`infra/`）。いつでも作り直せるようにする |

## 2. 構成

```mermaid
flowchart LR
    U[スマホのブラウザ] -- HTTPS --> CF[CloudFront<br>xxxx.cloudfront.net]
    CF -- HTTP（CloudFront からだけ受ける） --> EC2
    subgraph EC2["EC2 t4g.small（Docker）"]
        FE[frontend<br>Next.js] -- /api --> BE[backend<br>Spring Boot]
        BE --> DB[(PostgreSQL<br>EBS に保存)]
    end
    U -- 写真のアップロード・表示<br>（署名付き URL） --> S3[(S3<br>写真)]
    BE --> S3
    DB -. 毎日のバックアップ .-> S3B[(S3<br>DB のバックアップ)]
    GH[GitHub Actions] -- OIDC --> ECR[ECR] & SSM[SSM]
    SSM -- デプロイの命令 --> EC2
```

| もの | AWS のサービス | 内容 |
|---|---|---|
| 入口（HTTPS） | CloudFront | `https://xxxx.cloudfront.net` の URL で公開する（独自のドメインは買わない）。HTTPS の証明書は CloudFront のものを使う。キャッシュは、画面の部品（`/_next/static/*`）だけ。ほかは毎回 EC2 へ送る |
| アプリと DB | EC2 t4g.small（ARM、メモリ 2GB）1 台、EBS 20GB | Docker で frontend、backend、PostgreSQL を動かす（いまの `docker-compose.yml` と同じ形）。CloudFront から frontend へ届き、`/api` は Next.js が backend へ回す |
| 写真 | S3（非公開） | いまと同じく、署名付き URL でブラウザと直接やり取りする |
| DB のバックアップ | S3 | 毎日 `pg_dump` を S3 に置く。環境を消す前にも取る |
| コンテナのイメージ | ECR | GitHub Actions が ARM 用にビルドして置く |
| デプロイ | GitHub Actions ＋ SSM | GitHub Actions は OIDC（長く使える鍵を持たない方式）で AWS に入り、SSM（EC2 に命令を送る仕組み）で「新しいイメージに入れ替える」を送る |
| 予算の通知 | AWS Budgets | 月 10 ドル。メールの宛先は Terraform の変数で渡し、リポジトリには書かない |

### 守り

- EC2 は、CloudFront からの通信だけを受ける（AWS が公開している CloudFront の IP の一覧で絞る）。SSH の口は開けない（作業は SSM で行う）
- DB は EC2 の中だけで使い、外に開けない
- S3 は非公開のまま。写真は署名付き URL（15 分）だけで見られる（NFR-03）
- 秘密の値（DB のパスワードなど）は、SSM Parameter Store に置き、リポジトリには書かない
- OpenStreetMap のタイルのため、`Referrer-Policy` は `strict-origin-when-cross-origin` のまま（docs/prototype-results.md の 3 章）

## 3. 費用（東京、1 ドル 150 円で計算）

AWS が公開している料金のデータ（Price List）で、2026-12-16 に東京の値段を確かめた。1 か月は 730 時間で計算した。

### 単価

| もの | 単価 |
|---|---|
| EC2 t4g.small（Linux） | 0.0216 ドル／時 |
| EC2 t4g.medium（参考） | 0.0432 ドル／時 |
| EBS gp3 | 0.096 ドル／GB・月 |
| 公開 IPv4 アドレス（使用中も、使っていなくても） | 0.005 ドル／時 |
| S3 Standard | 0.025 ドル／GB・月 |
| ECR | 0.10 ドル／GB・月 |
| ALB（参考） | 0.0243 ドル／時 ＋ 0.008 ドル／LCU・時 |
| Fargate ARM（参考） | 0.04045 ドル／vCPU・時、0.00442 ドル／GB・時 |
| RDS PostgreSQL db.t4g.micro シングル AZ（参考） | 0.025 ドル／時、ストレージ 0.138 ドル／GB・月 |

### 1 か月ずっと動かしたとき

| 構成 | 1 か月 | 内訳 |
|---|---|---|
| **EC2 1 台（決定）** | **約 21 ドル（約 3,200 円）** | EC2 15.8、EBS 20GB 1.9、公開 IPv4 3.7、S3・ECR 0.2。CloudFront は無料の範囲（月 1TB まで）に収まる見込み |
| EC2＋RDS | 約 43 ドル（約 6,400 円） | 上に RDS 21.0 を足す |
| ECS＋ALB＋RDS | 約 82 ドル（約 12,000 円） | ALB 18.9、公開 IPv4 4 つ 14.6、Fargate 27.0、RDS 21.0 |

### 止めている間

- EC2 を止めると、EC2 の時間の料金はかからない。かかるのは EBS（約 1.9 ドル）と S3・ECR（約 0.2 ドル）で、**月 2 ドルほど**
- 公開 IPv4 は、EC2 を止めると手放す（固定の IP（Elastic IP）は使わない。止めている間も料金がかかるため）。動かし直すと IP が変わるので、CloudFront の行き先を Terraform で更新する（手順は 4 章）
- 参考：RDS は止めても 7 日で自動で起動し、止めている間もストレージの料金はかかる（AWS のドキュメントで確かめた）。EC2 1 台の構成では、この心配がない

## 4. 運用（止める・動かす・消す・作り直す）

次の PR で、手順をスクリプトと README にする。ここでは流れだけを書く。

| すること | 流れ |
|---|---|
| 初めて作る | Terraform の状態を置く S3 バケットを作る → `terraform apply` → イメージをビルドして ECR に置く → EC2 で起動 → 本番の URL でスモークテスト |
| 止める（公開しない間） | DB のバックアップを S3 に取る → EC2 を止める |
| 動かす | EC2 を起動 → `terraform apply`（CloudFront の行き先を新しい IP に）→ スモークテスト |
| 消す（講師の承認のあと） | DB のバックアップを S3 に取る → EBS のスナップショットを取る → `terraform destroy`（写真とバックアップの S3 バケットは残す設定にする）。残したものにかかる料金を確かめる |
| 作り直す | `terraform apply` → バックアップから DB を戻す → 写真は S3 に残っている |

## 5. まだ決めていないこと（次の PR で決める）

- Terraform の状態（どこまで作ったかの記録）を置く S3 バケットの名前と作り方
- CloudFront から届いたことを、Spring Boot に HTTPS として扱わせる方法（Cookie の `Secure` のため）
- DB のバックアップを何日分残すか
