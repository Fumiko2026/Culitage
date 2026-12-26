# Culitage（世界遺産ごはん旅団）

**世界遺産がある国の料理を仲間と作って、旅団の世界地図をスタンプで埋めていく、スマホ向けの Web アプリです。**

仲間と「旅団」を組み、世界遺産を 1 つ選んで、その国の料理を作り、写真を投稿します。投稿するとその遺産にスタンプが押され、地図にピンが立ち、国に色が付きます。「旅・料理・ジャズが好き」という作者の気持ちから生まれた、スクールの最後の課題です。

| ログイン（ゲストで試せる） | 旅団ホーム（お題・地図・タイムライン） | 世界遺産の詳細 |
|---|---|---|
| <img src="docs/images/screen-login.png" width="250" alt="ログイン画面。ゲスト用の ID とパスワードと「ゲストで試す」ボタン"> | <img src="docs/images/screen-home.png" width="250" alt="旅団ホーム。いまのお題と、スタンプのピンが立った世界地図"> | <img src="docs/images/screen-site.png" width="250" alt="古都京都の文化財の詳細。日本の料理を探すリンクと地図"> |

## 試してみる

- **URL**：https://d21t8bty8z3xlu.cloudfront.net （費用を抑えるため、公開していない間はサーバーを止めています）
- **ゲストのログイン**：ログイン画面の「ゲストで試す」を押すか、次の値を入れてください。

  | ユーザー ID | パスワード |
  |---|---|
  | `culitage_guest` | `sekai-gohan` |

  ゲストは、見本の旅団（スタンプ 4 つ、投稿 4 件）で、投稿やお題の設定を試せます。みんなで使うアカウントなので、毎日 4:30 に最初の状態に戻ります。プロフィールの変更と招待はできません。

## できること

| 機能 | 内容 |
|---|---|
| 旅団 | 旅団を作り、招待リンク（7 日間有効）で仲間を呼ぶ。団長と団員で、できることが違う（キック、他人の投稿の削除は団長だけ） |
| 世界遺産 | 1,200 件以上の世界遺産を、名前・国・地域・区分・スタンプの有無で探す。ユネスコ公式ページと Wikipedia へのリンク |
| お題 | 旅団で「次はこの遺産の国の料理を作ろう」と決める。だれかが投稿すると「お題クリア！」 |
| ごはん投稿 | 写真 1〜4 枚、料理名、メモ、作り方、参考にしたレシピの URL。料理を探すための検索リンクも出す |
| スタンプと地図 | 投稿した遺産にピン、その国に色。「スタンプ 12 / 1,273・8 か国」のように数える |

## 技術スタック

| 役割 | 技術 | 選んだ理由 |
|---|---|---|
| フロントエンド | Next.js 16（TypeScript）、Tailwind CSS 4、Leaflet | スマホの画面を手早く作れる。地図は Leaflet と OpenStreetMap のタイル |
| バックエンド | Spring Boot 4（Java 21）、Spring Security、Spring Session JDBC | スクールで学んだ Java で、認証と権限をきちんと作る |
| データベース | PostgreSQL 18、Flyway | 権限やデータの整合を、外部キーと CHECK 制約でも守る |
| 写真 | Amazon S3（署名付き URL） | 写真をサーバーに通さず、ブラウザから直接送る |
| インフラ | AWS（EC2、CloudFront、S3、ECR、SSM）、Terraform | 小さな利用者数に合う、安い構成（月 約 21 ドル） |
| CI/CD | GitHub Actions | main に入ったら、テストからデプロイまで自動 |
| テスト | JUnit 5、Testcontainers、Vitest、Playwright | 本物の DB と S3 互換のストレージを使って確かめる |

## インフラ構成

![インフラ構成図：ブラウザ → CloudFront → EC2（Next.js、Spring Boot、PostgreSQL を Docker で）、写真は S3、GitHub Actions が OIDC で ECR と SSM を使ってデプロイ](docs/images/architecture.svg)

- **EC2 1 台にまとめた**：ECS＋ALB＋RDS（月 約 82 ドル）、EC2＋RDS（月 約 43 ドル）と費用を比べて決めました。止めている間は月 約 2 ドルです（[比べた表](docs/deploy-aws.md#3-費用東京1-ドル-150-円で計算)）。
- **入口は CloudFront だけ**：EC2 は CloudFront からの通信しか受けません。SSH の口は開けず、作業は SSM で行います。
- **鍵を持たない**：GitHub Actions は OIDC で一時的な権限をもらい、EC2 は IAM ロールで S3 を使います。DB のパスワードは SSM Parameter Store に置いています。
- **Terraform で作り直せる**：環境はすべて [`infra/aws`](infra/aws) のコードです。消しても、写真とバックアップの S3 は残ります。
- **CD**：main に入ると、テスト（単体・E2E）→ ARM のイメージを ECR へ → SSM で EC2 にデプロイ → スモークテスト（[`cd.yml`](.github/workflows/cd.yml)）。

## 工夫したところ

- **権限と、存在を隠すルール**：ログインしていなければ 401、旅団の外の人には 404（旅団があることも教えない）、団員だが権限がなければ 403。権限は毎回 DB で確かめるので、キックはすぐ効きます。
- **写真の守り**：S3 は非公開で、写真は 15 分だけ使える URL で見せます。届いた写真は、ファイルの先頭のバイトで本当に画像かを確かめます。使われなかった写真は 24 時間後に消します。
- **ログインの守り**：パスワードは BCrypt、CSRF トークン、同じ ID で 5 回失敗したら 15 分止める（ゲストを除く）。
- **データの出典を守る**：世界遺産のデータは Wikidata（CC0）から取り込みました。ユネスコの一覧データは再掲載に許可が要るので、公式ページへのリンクだけにしています。外部のレシピや写真は載せません。
- **テスト**：バックエンド 113 件（API ごとに、許される場合と 401・403・404 を確かめる。OpenAPI の定義と応答の形が合っているかも確かめる）、フロント 39 件、E2E 6 件。

## ドキュメント

設計は、フェーズごとに書いてから作りました。

| 文書 | 内容 |
|---|---|
| [要件定義](docs/requirements.md) | 機能、権限、データのライセンス |
| [開発プラン](docs/development-plan.md) | Phase 0〜9 の進め方 |
| [技術検証と画面のプロトタイプ](docs/prototype-results.md) | Wikidata の取り出し、地図の色塗りの試作 |
| [DB 設計](docs/db-design.md) | テーブルと制約 |
| [API 設計](docs/api-design.md) | API の一覧と権限（[OpenAPI](docs/api/openapi.yaml)） |
| [テストの方針](docs/testing.md) | テストの種類と書き方 |
| [AWS へのデプロイ](docs/deploy-aws.md) | 構成、費用の比較、止め方・作り直し方 |
| [無形文化遺産の食シリーズ 候補](docs/ich-food-candidates.md) | 次に作る機能の調査 |

## 手元で動かす

Docker、Java 21、Node.js（`.nvmrc` の版）が必要です。

```bash
docker compose --profile app up --build
```

http://localhost:3000 を開きます。ゲスト（上の ID とパスワード）でも入れます。DB とストレージだけをコンテナで動かし、バックエンドとフロントを手元で動かすこともできます。

```bash
docker compose up -d
cd backend && ./gradlew bootRun
cd frontend && npm install && npm run dev
```

テスト：`cd backend && ./gradlew test`、`cd frontend && npm test`、E2E は `cd frontend && npm run build && npm run e2e`（詳しくは [テストの方針](docs/testing.md)）

## これから

ユネスコの無形文化遺産の食シリーズ（和食、フランスの美食術など）、みんなで同じ遺産の料理を作る「今週の世界遺産」、制覇バッジ、お題に合うジャズのおすすめ（[要件定義の 5 章](docs/requirements.md#5-将来の機能mvp-の後)）。

## データの出典

- 世界遺産のデータ：[Wikidata](https://www.wikidata.org/)（CC0）
- 各遺産の公式情報：[UNESCO World Heritage Centre](https://whc.unesco.org/)（リンクのみ）
- 地図：[OpenStreetMap](https://www.openstreetmap.org/copyright) contributors、国境は [Natural Earth](https://www.naturalearthdata.com/)（パブリックドメイン）
- 見本の旅団の料理の絵は、このリポジトリで描いたものです
