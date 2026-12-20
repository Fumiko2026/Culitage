# Culitage（世界遺産ごはん旅団）

仲間と「旅団」を組み、世界遺産の土地の料理を作って写真を投稿し、旅団の世界地図をスタンプで埋めていくアプリ。スクールの最後の課題として開発する。

## ドキュメント

- [要件定義](docs/requirements.md)
- [開発プラン](docs/development-plan.md)
- [技術検証と画面のプロトタイプの結果](docs/prototype-results.md)
- [DB 設計](docs/db-design.md)
- [API 設計](docs/api-design.md)（[OpenAPI](docs/api/openapi.yaml)）
- [テストの方針](docs/testing.md)
- [AWS へのデプロイ](docs/deploy-aws.md)
- [無形文化遺産の食シリーズ 候補一覧](docs/ich-food-candidates.md)

## 技術スタック

Next.js（TypeScript）／Spring Boot（Java 21）／PostgreSQL／Amazon S3／AWS

## 手元で動かす

Docker、Java 21、Node.js（`.nvmrc` の版）が必要。

```bash
docker compose --profile app up --build
```

http://localhost:3000 を開く。DB とストレージだけをコンテナで動かし、バックエンドとフロントを手元で動かすこともできる：

```bash
docker compose up -d
cd backend && ./gradlew bootRun
cd frontend && npm install && npm run dev
```

テスト：`cd backend && ./gradlew test`、`cd frontend && npm test`（詳しくは [テストの方針](docs/testing.md)）

## 進め方

フェーズごとにブランチを切り、PR を作ってからマージする。詳しくは [CLAUDE.md](CLAUDE.md) と要件定義の 11 章。

## データの出典

- 世界遺産のデータ：[Wikidata](https://www.wikidata.org/)（CC0）
- 各遺産の公式情報：[UNESCO World Heritage Centre](https://whc.unesco.org/)（リンクのみ）
