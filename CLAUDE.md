# CLAUDE.md

Culitage（世界遺産ごはん旅団）は、世界遺産の料理を仲間と作って投稿するアプリ（スクール課題）。要件は `docs/requirements.md` を正とする。要件を変える場合は、先に `docs/requirements.md` を更新する。

## 構成

- `docs/`：設計ドキュメント
- `prototype/`：Phase 3 の技術検証（作り捨て）。Wikidata の取り出し（`wikidata/`）、世界遺産の JSON（`data/`）、地図の試作（`map/`）。結果は `docs/prototype-results.md`
- `prototype/screens/`：Phase 4 の画面のプロトタイプ（Next.js。データはブラウザの localStorage。作り捨て）
- `backend/src/main/resources/db/migration/`：DB のマイグレーション（Flyway）。`V2__heritage_data.sql` は `tools/heritage/make_migration.py` で作る（手で書き換えない）。一度 main に入ったマイグレーションは書き換えず、新しい番号のファイルで足す
- `tools/heritage/`：世界遺産のマイグレーションを作るスクリプト
- `docs/api/openapi.yaml`：API の定義。`docs/api-design.md` と食い違ったら、先に `api-design.md` を直す
- `backend/`：Spring Boot（Java 21、Gradle）。パッケージは `com.culitage`
- `frontend/`：Next.js（TypeScript、Tailwind CSS）。Next.js は新しい版なので、書く前に `frontend/AGENTS.md` のとおり `node_modules/next/dist/docs/` を読む
- テストの書き方は `docs/testing.md`。API を作るときは、許される場合と拒否される場合（401・403・404）の両方をテストする

## ブランチ運用

- **`main` へ直接 push しない**（無料プランのプライベートなので、ブランチ保護は使えない）。
- 機能・修正ごとにブランチを切り、PR を作ってからマージする（squash マージ）。
- ブランチ名：`feat/...`、`fix/...`、`docs/...`、`chore/...`
- コミットメッセージは日本語でよい。1 つの変更を 1 つの意図でまとめる。
- マージは、ユーザーが指示したときだけ行う。
- コミットは GitHub の noreply アドレス（リポジトリ内の git 設定）を使う。実メールアドレスだと push が拒否される。

## 方針

- 秘密情報（トークン、キー、`.env`）はコミットしない。
- 依存関係は、使う Phase で追加する（先回りして入れない）。
- ライブラリやサービスの使い方は、記憶に頼らず公式ドキュメントで確かめる。
- 世界遺産データは Wikidata（CC0）から取り込む。UNESCO 公式の一覧データは再掲載に書面の許可が必要なので取り込まず、公式ページへのリンクだけにする（`docs/requirements.md` 7 章）。
- 外部のレシピ本文・写真・音楽は転載しない（リンクや埋め込みのみ）。
