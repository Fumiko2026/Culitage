# DB 設計

[requirements.md](requirements.md) と、[prototype-results.md](prototype-results.md) の「Phase 5（DB 設計）への入力」をもとにした、PostgreSQL のスキーマ設計。

| もの | 置き場所 |
|---|---|
| 表の作成（Flyway のマイグレーション） | `backend/src/main/resources/db/migration/V1__init.sql` |
| 世界遺産と国のデータ（Flyway のマイグレーション） | `backend/src/main/resources/db/migration/V2__heritage_data.sql`（`tools/heritage/make_migration.py` で作る。手で書き換えない） |
| スキーマの確認 | `tools/db/schema-check.sql`（5 章。Phase 6 で Java のテストに移す） |

> マイグレーション：表の作成や変更を、番号付きの SQL ファイルとして順に残すしくみ。Flyway（Spring Boot でよく使う道具）が、まだ流していないファイルだけを順に流す。一度流したファイルは書き換えず、変更は新しい番号のファイルで足す。

## 1. 方針と決定事項

| 項目 | 決定 | 理由 |
|---|---|---|
| 主キー | UUID v7（PostgreSQL 18 の `uuidv7()`） | 時刻順に並ぶので、タイムラインの並びとページ分けに使える。RaiseChat と同じ |
| 招待リンクの ID | `gen_random_uuid()`（UUID v4、乱数 122 ビット） | URL に載る値なので、推測されにくさを優先する（v7 は先頭が時刻） |
| 世界遺産の ID | ユネスコの登録番号（`integer`） | 公式ページの URL（`https://whc.unesco.org/en/list/{番号}`）と、画面の URL（`/sites/{番号}`）にそのまま使える |
| 国の ID | ISO 3166-1 の 3 文字のコード（`JPN` など） | 地図の国境データ（Natural Earth）とつなぐため |
| 日時 | `timestamptz` | タイムゾーンを持つ。表示は Asia/Tokyo |
| 団長 | `brigade_members.role`（`leader`／`member`）。旅団に 1 人だけ（一意インデックス） | 権限の確認が「団員の行を 1 つ見る」だけで済む |
| スタンプ | **表を作らず、投稿から計算する**（FR-MAP-05） | 投稿の削除・キックで、自動的に正しくなる。速さは 5 章で確認した |
| お題 | 旅団の行に持つ（遺産、決めた人、決めた日時） | 旅団に 1 つだけ。履歴は要件にない |
| キック・抜ける | `brigade_members` の行を消すと、その人の投稿・写真の行・招待リンクが連鎖して消える | FR-TEAM-05。外部キーで保証するので、アプリの消し忘れが起きない |
| 写真 | `photos` の 1 つの表に、料理の写真とアバターを入れる。ファイル本体は S3 | アップロードと検証の流れ（[api-design.md](api-design.md) の 4 章）を 1 つにする |
| スキーマの管理 | Flyway。Hibernate の自動生成は使わない | 履歴が残る。CI でも同じマイグレーションを検証する |
| ログインのセッション | Spring Session（JDBC）の表を V1 に入れる | RaiseChat と同じ（再起動してもログインが切れない） |

## 2. ER 図

```mermaid
erDiagram
    users ||--o{ brigade_members : "所属"
    brigades ||--o{ brigade_members : "団員（団長は 1 人）"
    brigade_members ||--o{ invites : "発行"
    brigade_members ||--o{ posts : "投稿"
    sites ||--o{ posts : "どの遺産の料理か"
    sites |o--o{ brigades : "お題"
    posts ||--o{ photos : "写真（1〜4 枚）"
    users ||--o{ photos : "アップロード"
    users |o--o| photos : "アバター"
    sites ||--o{ site_countries : "ある国"
    countries ||--o{ site_countries : ""

    users {
        uuid id PK
        text login_id "大文字小文字を区別せず一意"
        text password_hash "BCrypt"
        text display_name "20 文字まで"
        uuid avatar_photo_id FK
    }
    brigades {
        uuid id PK
        text name "30 文字まで"
        integer topic_site_id FK "お題"
        uuid topic_set_by FK "お題を決めた人"
        timestamptz topic_set_at
    }
    brigade_members {
        uuid brigade_id PK
        uuid user_id PK
        text role "leader / member"
        timestamptz joined_at
    }
    invites {
        uuid id PK "乱数の UUID"
        uuid brigade_id FK
        uuid created_by FK
        timestamptz expires_at "7 日後"
        timestamptz revoked_at
    }
    posts {
        uuid id PK
        uuid brigade_id FK
        uuid author_id FK
        integer site_id FK
        text dish_name "60 文字まで"
        text memo "300 文字まで"
        text recipe "3000 文字まで"
        text reference_url "http/https"
    }
    photos {
        uuid id PK
        uuid owner_id FK
        text purpose "post / avatar"
        uuid post_id FK "付けるまでは NULL"
        smallint position "1〜4"
        text content_type "JPEG/PNG/WebP"
        bigint size_bytes "10MB まで"
        text storage_key "S3 のキー"
        timestamptz verified_at
    }
    sites {
        integer id PK "ユネスコの登録番号"
        text wikidata_qid
        text name_ja
        text name_en
        float latitude
        float longitude
        smallint inscribed_year
        text category "cultural / natural / mixed"
        text wikipedia_ja_url
        text wikipedia_en_url
    }
    countries {
        char code PK "ISO 3 文字"
        text name_ja
        text name_en
        text continent
    }
    site_countries {
        integer site_id PK
        char country_code PK
    }
```

## 3. 設計のポイント

### 3.1 旅団と団員

- 旅団を作ると、作った人が `role = 'leader'` の団員になる（同じトランザクション）。団長が旅団に 1 人だけであることは、一意インデックス（`brigade_members_one_leader`）で守る。
- 団長は抜けられない（要件定義書 3 章）。これはアプリが守る（旅団の削除では、団長の行も連鎖して消えるので、DB の制約にはしない）。
- 旅団を削除すると、団員・招待リンク・投稿・写真の行が連鎖して消える。S3 の写真のファイルは、アプリが行を消す前にキーを集め、コミットの後で消す（[api-design.md](api-design.md) の 4.3 節）。

### 3.2 投稿は「団員の行」にぶら下げる

`posts` の外部キーは、`users` ではなく **`brigade_members` の（旅団、ユーザー）の組**を指す。これで、次の 2 つを DB が保証する。

1. 団員でない人は、その旅団に投稿できない
2. 団員が抜けた・キックされたら、その旅団への投稿が消える（FR-TEAM-05）。写真の行も `photos.post_id` の連鎖で消える

同じ人がほかの旅団にした投稿は残る。ユーザーとしても残る。

招待リンクも同じ形で、**発行した人が抜けたら、その人が発行したリンクも消える**（6 章の決定 1）。

### 3.3 お題とお題クリア

- お題は `brigades.topic_site_id`、決めた人は `topic_set_by`、決めた日時は `topic_set_at`。遺産と日時は、そろって入るかそろって空（CHECK）。
- 決めた人が抜けた・キックされたら、**お題は残し、決めた人だけを空にする**（6 章の決定 2）。`topic_set_by` は団員の表の（旅団、ユーザー）の組を指し、団員の行が消えると `ON DELETE SET NULL (topic_set_by)` で空になる。団員でない人を、決めた人にはできない。画面は「〇〇さんが決めました」を出さない。
- **お題クリア**（FR-TEAM-07）は表に持たず、計算する：お題の遺産への、`created_at >= topic_set_at` の最初の投稿。お題を決める前からあった投稿では、クリアにしない（Phase 4 の決定）。クリアした投稿が消えたら、次の投稿がクリアになる（なければクリアでなくなる）。

```sql
SELECT p.* FROM brigades b
  JOIN posts p ON p.brigade_id = b.id AND p.site_id = b.topic_site_id AND p.created_at >= b.topic_set_at
 WHERE b.id = :brigadeId
 ORDER BY p.created_at, p.id
 LIMIT 1;
```

### 3.4 スタンプ（表を作らない）

スタンプ ＝ その旅団の投稿がある遺産。色が付く国 ＝ その遺産のある国。

```sql
-- スタンプ（遺産ごとの最初の投稿日時と投稿数）
SELECT site_id, min(created_at) AS first_posted_at, count(*) AS post_count
  FROM posts WHERE brigade_id = :brigadeId GROUP BY site_id;

-- 色が付く国の数
SELECT count(DISTINCT sc.country_code)
  FROM posts p JOIN site_countries sc USING (site_id) WHERE p.brigade_id = :brigadeId;
```

インデックス `posts (brigade_id, site_id, id)` を使う。投稿を消せばスタンプも消える（FR-MAP-05）ので、スタンプの表と投稿の表がずれることがない。

### 3.5 写真

- アップロードしてから投稿する流れなので、`photos.post_id` は、投稿に付けるまで NULL。
- 先頭バイトを確かめた写真だけ（`verified_at` あり）を投稿に付けられる（CHECK）。
- 投稿の中の順番（`position`、1〜4）は重ならない。並べ替えでは一時的に重なるので、確かめるのはコミットのとき（`DEFERRABLE INITIALLY DEFERRED`）。
- 1 投稿に 1〜4 枚（FR-POST-01）の「1 枚以上」は、DB では書けないのでアプリが守る。
- 投稿に使われないままの写真は、作成から 24 時間たったら掃除する（部分インデックス `photos_orphan_idx`）。
- アバターは `users.avatar_photo_id` で指す。

### 3.6 世界遺産と国のデータ

- Phase 3 で作った Wikidata の JSON（`prototype/data/world-heritage-sites.json`）と、地図の国境データ（`prototype/screens/public/data/countries.geojson`）から、`tools/heritage/make_migration.py` が `V2__heritage_data.sql` を作る。国の日本語名と大陸は Natural Earth から取る。
- `INSERT ... ON CONFLICT DO UPDATE`（あれば更新、なければ追加）で書くので、**年 1 回（7 月頃）の新しい登録のときは、同じスクリプトで新しい番号のマイグレーション（たとえば `V7__heritage_2027.sql`）を作る**。V2 は書き換えない。
- 一覧からなくなった遺産（抹消・統合）は、自動では消さない。投稿が残っているかもしれないので、そのときに手で決める。
- 遺産の検索（名前、国、地域、区分）は、Phase 4 と同じく画面の側で行う（全 1,273 件を 1 回で読む。[api-design.md](api-design.md) の 2.3 節）。そのため、DB に検索用のインデックスは作らない。

### 3.7 データの直し（2026-12-16）

マイグレーションを試したら、DB の制約で Wikidata のデータの誤りが見つかった。

| 見つかったこと | 対応 |
|---|---|
| 英語名がない遺産が 4 件（ビガン、カラル遺跡、パハルプール、Stećci）。Wikidata で、英語のラベルが「多言語（`mul`）」のラベルに移されていた | 取り出しの SPARQL で、英語名がなければ多言語のラベルを使うようにした（`prototype/wikidata/`）。1 件（Stećci）は、日本語名も英語名もなく、名前が出ない状態だった |
| セレンゲティ国立公園の登録年が 1960 年（国立公園になった年） | 世界遺産の登録は 1978 年から。それより前の年は空にする（画面には「—」） |

データを取り直したら、ほかに 1 件（マノヴォ＝グンダ・サン・フローリス国立公園の位置）が Wikidata の更新で変わっていた。件数（1,273 件、日本語名 943 件など）は変わらない。

## 4. 将来の機能への備え（いまは表を作らない）

要件定義書 5 章の機能は、あとから表や列を足せば入る。

| 機能 | 足すもの |
|---|---|
| 無形文化遺産の食シリーズ | 表 `ich_elements`（8 件を手で登録）。`posts` に `ich_element_id` を足し、`site_id` を NULL にできるようにして、「どちらか一方」を CHECK で守る |
| 今週の世界遺産 | 表 `weekly_sites`（週の始まりの日、遺産）。`posts` に「今週の遺産への投稿か」を足す。ほかの旅団の人に見せるのは、この印がある投稿だけ（FR-POST-05 の例外） |
| 制覇バッジ | 条件は、投稿・`sites.category`・`countries.continent` から計算できる。もらった日を残すなら、表 `brigade_badges` を足す |
| リアクション、コメント | 表 `post_reactions`、`post_comments`（投稿に連鎖して消える） |

## 5. 確認の結果（2026-12-16）

Docker の PostgreSQL 18 で、V1、V2 を空の DB に流し、`tools/db/schema-check.sql` を動かした。**すべて通った**。

| 確かめたこと | 結果 |
|---|---|
| 世界遺産・国の件数 | 遺産 1,273 件、国 175 か国、遺産と国 1,389 行。国のない遺産は 0 件 |
| V2 をもう一度流す（年 1 回の更新の代わり） | エラーなし。件数も同じ |
| 制約 | ユーザー ID の形式と重複（大文字小文字を区別しない）、表示名・旅団名・料理名の長さ、団長は 1 人、お題の遺産と日時がそろう、ない遺産への投稿、`javascript:` の参考 URL、団員でない人の投稿、SVG の写真、10MB を超える写真、未検証の写真を投稿に付ける、をすべて拒否した |
| 写真の並べ替え | 1 枚目と 2 枚目の入れ替えができた |
| スタンプ・お題クリア | 4 件の投稿から、スタンプ 3 つ、色の付く国 3 か国。お題を決める前の投稿はクリアにならない |
| キック | 投稿・写真の行・その人の招待リンクが消え、スタンプが 3 → 2 つになった。お題を決めた人が抜けると、お題は残り、決めた人は空になる。団員でない人は、お題を決めた人にできない |
| 旅団の削除 | 団員・投稿が消え、ユーザーは残る |

**速さ**：100 旅団 × 50 人、投稿 20 万件（1 旅団に 2,000 件）を入れて測った。

| 処理 | 時間 |
|---|---|
| スタンプの計算（1 旅団） | 約 1.5 ミリ秒 |
| 色が付く国の数 | 約 1.7 ミリ秒 |
| タイムラインの最新 20 件 | 約 0.03 ミリ秒 |

想定（仲間内の数十人。NFR-04）よりずっと多くても速いので、**スタンプは表を作らず、毎回計算する**。

動かし方（Docker が必要）：

```bash
docker run -d --name culitage-db-check -e POSTGRES_PASSWORD=check -e POSTGRES_DB=culitage postgres:18
for f in backend/src/main/resources/db/migration/V*.sql tools/db/schema-check.sql; do
  docker exec -i culitage-db-check psql -q -v ON_ERROR_STOP=1 -U postgres -d culitage < "$f" || break
done
docker rm -f culitage-db-check
```

## 6. 決めたこと（2026-12-16）

1. **招待リンクを発行した人が旅団を抜けたら、そのリンクも使えなくする**。抜けた人のリンクで、新しい人が入ってくるのを防ぐため
2. **お題を決めた人が抜けたら、お題は残し、決めた人の名前は残さない**
