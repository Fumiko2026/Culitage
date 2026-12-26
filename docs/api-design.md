# API 設計

[requirements.md](requirements.md)、[prototype-results.md](prototype-results.md)（Phase 4 の画面）、[db-design.md](db-design.md) をもとにした API の設計。

| もの | 置き場所 |
|---|---|
| 共通方針、API の一覧と権限、写真の流れ、要件との対応 | 本書 |
| パラメータと応答の形まで書いた定義（OpenAPI） | [api/openapi.yaml](api/openapi.yaml) |

OpenAPI は、本書の一覧を機械で読める形にしたもの。Phase 6 で、ここからフロントの型を自動で作る（RaiseChat と同じ）。食い違ったら、先に本書を直す。

> REST API：URL（`/api/brigades/...`）とメソッド（GET＝読む、POST＝作る、PATCH＝一部を変える、PUT＝置き換える、DELETE＝消す）の組で、操作を表す API の作り方。
> OpenAPI：REST API の URL、受け取る値、返す値を、決まった形式（YAML）で書くための規格。

## 1. 共通方針

RaiseChat の方針をそのまま使う。違うところだけ書く。

### 1.1 URL と形式

| 項目 | 決定 |
|---|---|
| ベース | `/api`。バージョンは付けない（フロントと同時にデプロイするため） |
| 形式 | JSON（UTF-8）。項目名は camelCase |
| ID | UUID を文字列で返す。**世界遺産だけは、ユネスコの登録番号（数）** |
| 日時 | ISO 8601、UTC（例：`2026-12-16T01:23:45Z`）。Asia/Tokyo への変換はフロント |
| URL の作り | 旅団の中のもの（団員、投稿の一覧、招待リンク）は `/brigades/{brigadeId}/...`。ID だけで決まるもの（投稿、招待リンクを開く）は `/posts/{postId}`、`/invites/{inviteId}` と短くし、旅団はサーバーが引く |
| 応答 | 作成は `201`（作ったものを返す）。返すものがないときは `204` |
| リアルタイム通信 | 使わない（WebSocket なし）。画面を開いたときに読み込む（[development-plan.md](development-plan.md) の Phase 5） |

### 1.2 認証・CSRF

RaiseChat と同じ。

- ユーザー ID とパスワードでログインし、セッション Cookie（`SESSION`、`HttpOnly; Secure; SameSite=Lax`）を発行する。ログイン成功時にセッション ID を作り直す。新規登録が成功したら、そのままログイン済みにする。
- ログインの失敗は、ユーザー ID がない場合もパスワードが違う場合も、同じ応答（`401`、`BAD_CREDENTIALS`）にする。同じユーザー ID で 15 分間に 5 回失敗したら、15 分間ログインできない（`429`）。
- パスワードは 8〜72 バイト（BCrypt の入力の上限）。ログに出さない。
- **ゲスト**（FR-AUTH-04、05）：ユーザー ID `culitage_guest`、パスワード `sekai-gohan`。ログイン画面と README に載せる、公開の値（秘密ではない）。ログインは、ふつうのログイン API を使う。
  - 失敗の回数は数えない（だれかがわざと間違えて、ほかの人のゲストログインを止められないように）。
  - みんなで使うアカウントなので、次の操作は `403`（`GUEST_FORBIDDEN`）：プロフィールの変更（`PATCH /me`）、招待リンクの発行、招待リンクでの参加、旅団から抜ける。とくに参加を止めるのは、本物の旅団の投稿が、ゲストを使うすべての人に見えてしまうため（NFR-03）。
  - 毎日 4:30（日本時間）と起動のときに、ゲストのデータと見本の旅団を消して、作り直す。ゲストと見本の団長は、決まった UUID で見分ける。同じユーザー ID を先にほかの人が登録していたら、その人のデータには触らず、ゲストを作らない（ログに警告を出す）。
- CSRF 対策：`GET /api/csrf` で `XSRF-TOKEN` Cookie を受け取り、状態を変える API（POST、PUT、PATCH、DELETE）では、ヘッダー `X-XSRF-TOKEN` に同じ値を入れる。ないと `403`（`CSRF_INVALID`）。
- 同一オリジン（ALB が `/api` を Spring Boot へ振り分ける）。CORS は使わない。

> CSRF（クロスサイト・リクエスト・フォージェリ）：別のサイトに仕込まれたフォームなどで、ログイン中のユーザーに意図しない操作をさせる攻撃。合言葉（トークン）を確かめて防ぐ。

### 1.3 認可と、存在を隠すルール

権限の確認は、すべてサーバーで行う。画面のボタンの出し分けは使いやすさのためで、守りにはならない。

| 状況 | 応答 |
|---|---|
| ログインしていない | `401`（`UNAUTHENTICATED`） |
| その旅団の団員ではない（旅団、その投稿、その招待リンクの一覧） | `404`（`NOT_FOUND`）。旅団があることを教えない。画面は「見つからないか、団員だけが見られます」と出す |
| 団員だが、その操作の権限がない（団員がキックしようとした、他人の投稿を編集しようとした、など） | `403`（`FORBIDDEN`） |

- 権限は、リクエストのたびに DB で確かめる（キックがすぐ効くように、セッションに覚えない）。
- 確かめる順：「団員か（404）→ 操作してよいか（403）」。
- 世界遺産のデータ（`/api/sites`）は、ログインしていればだれでも読める。

### 1.4 エラーの形

RFC 9457 の Problem Details（`application/problem+json`）。`code` はフロントが分岐に使う決まった文字列、`detail` は人が読む文。

```json
{
  "type": "https://culitage.example/problems/validation-failed",
  "title": "入力が正しくありません",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "detail": "料理名は 1〜60 文字で入力してください",
  "errors": [{ "field": "dishName", "message": "1〜60 文字で入力してください" }]
}
```

| status | code | 使う場面 |
|---|---|---|
| 400 | `VALIDATION_FAILED` | 入力の形式・長さ・必須の違反。ない遺産、使えない写真（他人の、未検証、使用済み）も含む |
| 401 | `UNAUTHENTICATED` | ログインしていない、セッション切れ |
| 401 | `BAD_CREDENTIALS` | ログインの失敗 |
| 403 | `FORBIDDEN` | 権限がない |
| 403 | `GUEST_FORBIDDEN` | ゲストにはできない操作（1.2 節） |
| 403 | `CSRF_INVALID` | CSRF トークンがない・正しくない |
| 404 | `NOT_FOUND` | ない、または団員でないので見せない |
| 409 | `LOGIN_ID_TAKEN` | ユーザー ID がすでに使われている |
| 409 | `ALREADY_MEMBER` | すでにその旅団の団員 |
| 409 | `CONFLICT` | いまの状態ではできない（団長が抜ける、団長が自分をキックする、など。`detail` に理由） |
| 410 | `INVITE_EXPIRED` | 招待リンクの期限（7 日）が切れた |
| 410 | `INVITE_REVOKED` | 招待リンクが無効にされた |
| 429 | `TOO_MANY_ATTEMPTS` | ログインの失敗が続いた |
| 500 | `INTERNAL_ERROR` | 想定外のエラー。中身（スタックトレースや SQL）は返さない |

### 1.5 入力の制約

DB の CHECK 制約（`V1__init.sql`）と同じ値。API でも確かめ、`400` を返す（DB の制約違反を `500` にしない）。文字数は、前後の空白を除いて数える。

| 項目 | 制約 |
|---|---|
| ユーザー ID | `^[A-Za-z0-9_]{3,20}$`。大文字小文字を区別せず一意 |
| パスワード | 8〜72 バイト |
| 表示名 | 1〜20 文字 |
| 旅団名 | 1〜30 文字 |
| 料理名 | 1〜60 文字（必須） |
| ひとことメモ | 300 文字まで |
| 作り方 | 3,000 文字まで |
| 参考にしたレシピの URL | `http://` か `https://` で始まる、2,000 文字まで |
| 写真 | JPEG、PNG、WebP。1 枚 10MB まで。1 投稿に 1〜4 枚 |

### 1.6 ページ分け

| もの | 方式 |
|---|---|
| 投稿の一覧（タイムライン、遺産ごと） | **カーソル方式**。`limit`（既定 20、最大 50）と `before`（この投稿 ID より古いもの）。投稿の ID は UUID v7 で時刻順なので、ID をカーソルにする。応答は `{ "items": [...], "nextBefore": "..." }`。`nextBefore` が `null` なら、もうない |
| 旅団、団員、招待リンク | ページ分けしない（仲間内の人数では少ない） |
| 世界遺産 | 全 1,273 件を 1 回で返す（2.3 節） |

## 2. API の一覧と権限

### 権限の表記

| 表記 | 意味 |
|---|---|
| 誰でも | ログインしていなくてよい |
| ログイン | ログインしている人 |
| 団員 | その旅団の団員（団長を含む） |
| 団長 | その旅団の団長 |
| 投稿者 | その投稿を書いた本人 |
| 発行者 | その招待リンクを発行した本人 |

### 2.1 認証・プロフィール

| メソッド | パス | 権限 | 内容 | FR |
|---|---|---|---|---|
| GET | `/api/csrf` | 誰でも | CSRF トークンを発行（Cookie に入る） | — |
| POST | `/api/auth/signup` | 誰でも | 新規登録（ユーザー ID、パスワード、表示名）。ログイン済みになる | FR-AUTH-01 |
| POST | `/api/auth/login` | 誰でも | ログイン | FR-AUTH-02 |
| POST | `/api/auth/logout` | ログイン | ログアウト | FR-AUTH-02 |
| GET | `/api/me` | ログイン | 自分の情報（ユーザー ID、表示名、アバター） | FR-AUTH-03 |
| PATCH | `/api/me` | ログイン | プロフィールの変更（表示名、アバター。アバターは 4 章の流れでアップロードした写真の ID。`null` で外す） | FR-AUTH-03 |

### 2.2 旅団・団員・お題・招待

| メソッド | パス | 権限 | 内容 | FR |
|---|---|---|---|---|
| GET | `/api/brigades` | ログイン | 自分の旅団の一覧（旅団名、自分の役割、団員数、スタンプ数、お題） | — |
| POST | `/api/brigades` | ログイン | 旅団を作る（作った人が団長） | FR-TEAM-01 |
| GET | `/api/brigades/{brigadeId}` | 団員 | 旅団ホームの上の部分（旅団名、自分の役割、団員数、お題、お題クリア） | FR-TEAM-06、FR-TEAM-07 |
| PATCH | `/api/brigades/{brigadeId}` | 団長 | 旅団名の変更 | 3 章 |
| DELETE | `/api/brigades/{brigadeId}` | 団長 | 旅団の削除（団員、投稿、写真、招待リンクも消える） | 3 章 |
| PUT | `/api/brigades/{brigadeId}/topic` | 団員 | お題を決める・変える（遺産の番号）。決めた人と日時が記録される | FR-TEAM-06 |
| GET | `/api/brigades/{brigadeId}/stamps` | 団員 | 地図用。スタンプ（遺産ごとの最初の投稿日時と投稿数）、色を付ける国、スタンプ数、国の数、全遺産の数 | FR-MAP-01〜05 |
| GET | `/api/brigades/{brigadeId}/members` | 団員 | 団員の一覧（表示名、アバター、役割、参加日時） | FR-TEAM-04 |
| DELETE | `/api/brigades/{brigadeId}/members/{userId}` | 団長 | キック。その人の、この旅団への投稿・写真・招待リンクも消える。団長が自分を指定したら `409` | FR-TEAM-05 |
| POST | `/api/brigades/{brigadeId}/leave` | 団員 | 旅団から抜ける。消えるものはキックと同じ。団長は `409`（抜けずに旅団を削除する） | FR-TEAM-05 |
| GET | `/api/brigades/{brigadeId}/invites` | 団員 | 有効な招待リンクの一覧（発行した人、期限、自分が無効にできるか） | FR-TEAM-02 |
| POST | `/api/brigades/{brigadeId}/invites` | 団員 | 招待リンクを発行（7 日間有効、回数の上限なし） | FR-TEAM-02 |
| POST | `/api/brigades/{brigadeId}/invites/{inviteId}/revoke` | 発行者、団長 | 招待リンクを無効にする。ほかの団員のリンクは `403` | FR-TEAM-02 |
| GET | `/api/invites/{inviteId}` | ログイン | 招待リンクを開いたときの画面用。状態（有効／期限切れ／無効）、旅団名、団員数、自分がもう団員か | FR-TEAM-03 |
| POST | `/api/invites/{inviteId}/accept` | ログイン | 旅団に参加する。期限切れ・無効は `410`、団員なら `409` | FR-TEAM-03 |

- 招待リンクの URL は、画面の `/join/{inviteId}`。ID（乱数の UUID）を知っていることが「合言葉」になる。`GET /api/invites/{inviteId}` は、旅団名と団員数だけを返し、団員の名前や投稿は返さない。
- 招待リンクを開くのも、ログインしてから（Phase 4 の画面と同じ。ログインしていなければ、ログインのあとにこの画面へ戻る）。
- 旅団の一覧と旅団ホームの「お題クリア」は、投稿から計算する（[db-design.md](db-design.md) の 3.3 節）。

### 2.3 世界遺産

| メソッド | パス | 権限 | 内容 | FR |
|---|---|---|---|---|
| GET | `/api/sites` | ログイン | 全世界遺産（番号、日本語名、英語名、区分、登録年、緯度経度、国コード）と、国の一覧（日本語名、大陸） | FR-SITE-01、FR-SITE-03 |
| GET | `/api/sites/{siteId}` | ログイン | 世界遺産の詳細（上に加えて、ユネスコ公式ページと Wikipedia の URL） | FR-SITE-02 |

- **検索と絞り込み（名前、国、地域、区分、スタンプの有無）は、Phase 4 と同じく画面で行う**。全件で JSON が約 240KB（圧縮して送ると約 60KB。2026-12-16 に見積もった）で、一度読めば、入力のたびにサーバーへ聞かずにすぐ絞り込める。
- 世界遺産のデータは年 1 回しか変わらないので、ブラウザに 1 日覚えてもらう（`Cache-Control: private, max-age=86400` と `ETag`）。
- 遺産の詳細ページの「旅団の投稿」は、投稿の一覧 API（2.4 節）に `siteId` を付けて読む。
- 国境データ（約 140KB の GeoJSON）は、API ではなく、フロントの静的ファイル（`/data/countries.geojson`）として置く。

### 2.4 ごはん投稿

| メソッド | パス | 権限 | 内容 | FR |
|---|---|---|---|---|
| GET | `/api/brigades/{brigadeId}/posts` | 団員 | 投稿の一覧（新しい順、カーソル方式）。`siteId` を付けると、その遺産の投稿だけ | FR-POST-04、FR-SITE-04、FR-MAP-03 |
| POST | `/api/brigades/{brigadeId}/posts` | 団員 | 投稿する（遺産、料理名、メモ、作り方、参考 URL、写真 1〜4 枚）。応答に「この投稿でお題クリアになったか」を含める | FR-POST-01、FR-POST-02、FR-TEAM-07 |
| GET | `/api/posts/{postId}` | その旅団の団員 | 投稿を 1 件読む（編集画面） | FR-POST-03 |
| PATCH | `/api/posts/{postId}` | 投稿者 | 投稿の編集。写真は、並べた順の ID の一覧で置き換える（外した写真は消える） | FR-POST-03 |
| DELETE | `/api/posts/{postId}` | 投稿者、団長 | 投稿の削除（写真も消える）。投稿がなくなった遺産のスタンプは消える | FR-POST-03、FR-MAP-05、3 章 |

- 投稿には、遺産（番号、名前）、投稿した人（表示名、アバター）、写真の URL（4.2 節）、自分が編集・削除できるかを含める。
- 団員でない人には、投稿の存在を教えない（`404`。FR-POST-05、NFR-03）。
- 投稿の遺産は変えられない（PATCH で `siteId` を受け取らない）。別の遺産の料理なら、新しく投稿する。

### 2.5 写真のアップロード

| メソッド | パス | 権限 | 内容 | FR |
|---|---|---|---|---|
| POST | `/api/uploads` | ログイン | アップロードを始める（用途＝料理の写真かアバター、種類、サイズ）。S3 への署名付き POST を受け取る | FR-POST-01、FR-POST-06、FR-AUTH-03 |
| POST | `/api/uploads/{photoId}/complete` | アップロードした本人 | アップロードの完了を伝える。サーバーが中身の先頭を読んで、種類を確かめる | FR-POST-06 |

## 3. 権限表（要件定義書 3 章）との対応

| 操作 | 団員 | 団長 | API |
|---|---|---|---|
| ごはん投稿の作成・編集・削除（自分のもの） | ○ | ○ | `POST /brigades/{id}/posts`、`PATCH /posts/{id}`、`DELETE /posts/{id}` |
| お題の設定 | ○ | ○ | `PUT /brigades/{id}/topic` |
| 招待リンクの発行 | ○ | ○ | `POST /brigades/{id}/invites` |
| 招待リンクの無効化 | 自分が発行したもの | すべて | `POST /brigades/{id}/invites/{inviteId}/revoke` |
| 旅団名の変更 | - | ○ | `PATCH /brigades/{id}` |
| 団員のキック | - | ○ | `DELETE /brigades/{id}/members/{userId}` |
| 他人のごはん投稿の削除 | - | ○ | `DELETE /posts/{id}` |
| 旅団から抜ける | ○ | -（`409`） | `POST /brigades/{id}/leave` |
| 旅団の削除 | - | ○ | `DELETE /brigades/{id}` |

他人の投稿の**編集**は、団長でもできない（`403`）。

## 4. 写真の流れ（アップロードと表示）

写真のファイルは、**ブラウザと S3 の間を直接流れ**、サーバーを通さない（RaiseChat と同じ）。S3 のバケットは完全に非公開にする。

> 署名付き URL：S3 のファイルを、決まった時間だけ読み書きできる特別な URL。サーバーが「この人に、この時間だけ」と許可を付けて発行する。期限が切れたら使えない。

### 4.1 アップロード

```mermaid
sequenceDiagram
    participant B as ブラウザ
    participant API as Spring Boot
    participant S3 as S3

    Note over B: 写真を 1280px の JPEG に縮める（Phase 4 と同じ）
    B->>API: 1. POST /uploads（purpose、contentType、sizeBytes）
    API->>API: 種類とサイズを確かめ、photos の行を作る（未検証）
    API-->>B: 署名付き POST（url、fields、photoId）
    B->>S3: 2. POST（写真のファイル）
    S3-->>B: 204
    B->>API: 3. POST /uploads/{photoId}/complete
    API->>S3: サイズと先頭のバイトを読む
    API-->>B: 検証済みの写真（photoId、表示用の URL）
    B->>API: 4. POST /brigades/{id}/posts（photoIds）または PATCH /me（avatarPhotoId）
```

1. **始める**：種類（JPEG、PNG、WebP）とサイズ（10MB まで）を確かめ、`photos` に行を作る。S3 のキーは `{purpose}/{ユーザーの ID}/{photoId}`（ファイル名は入れない）。
2. **S3 へ直接送る**：署名付き POST。条件は、キー（完全一致）、`Content-Type`（完全一致）、サイズ（申告したサイズちょうど）、期限（5 分）。条件に合わないものは S3 が断る。
3. **完了を伝える**：サーバーが、S3 のファイルのサイズと、先頭のバイト（マジックナンバー：JPEG は `FF D8 FF`、PNG は `89 50 4E 47`、WebP は `RIFF`＋`WEBP`）を確かめる。合わなければ、ファイルと行を消して `400`。合えば検証済みにする。
4. **使う**：投稿の `photoIds`、またはプロフィールの `avatarPhotoId` に入れる。サーバーは、**自分がアップロードした、検証済みで、まだ使っていない、用途が合う**写真だけを受け付ける。

### 4.2 表示

- 投稿・団員・プロフィールを返すとき、写真とアバターに**署名付きの GET の URL（期限 15 分）**を入れて返す（`url`）。
- 投稿の一覧を読める人（団員）だけが投稿を受け取るので、URL を受け取れるのも団員だけ（NFR-03）。URL は 15 分で使えなくなるので、団員でなくなった人や、URL を知った外の人は、あとから見られない。
- 画面を開いたまま 15 分たつと写真が読めなくなる。そのときは一覧を読み直す（Phase 7 で、画像の読み込みの失敗を見て読み直す）。

### 4.3 削除と掃除

- 投稿を消す・編集で写真を外す・キックや抜けるで投稿が消える・旅団を消す：消える写真の S3 のキーを先に集め、**DB のコミットのあとで S3 のファイルを消す**（DB が失敗したら、ファイルは消さない）。
- アバターを変えたら、古い画像を消す。
- 投稿に使われないままの写真と、だれのアバターにもなっていない画像は、作成から 24 時間たったら、定期の処理（1 時間ごと）が S3 のファイルと行を消す。

## 5. 画面と API の対応（Phase 4 の 9 画面）

| 画面 | 開いたときに読む API | 操作で呼ぶ API |
|---|---|---|
| 1. ログイン／新規登録 | `GET /csrf` | `POST /auth/login`、`POST /auth/signup` |
| 2. 旅団一覧 | `GET /brigades` | `POST /brigades` |
| 3. 旅団ホーム | `GET /brigades/{id}`、`GET /brigades/{id}/stamps`、`GET /brigades/{id}/posts`、`GET /sites`（地図のピンの位置） | `PUT /brigades/{id}/topic`（次のお題）、`DELETE /posts/{id}` |
| 4. 世界遺産を探す | `GET /sites`、`GET /brigades/{id}/stamps`（スタンプの有無） | — |
| 5. 世界遺産の詳細 | `GET /sites/{siteId}`、`GET /brigades/{id}/posts?siteId=…` | `PUT /brigades/{id}/topic`（お題にする） |
| 6. 投稿の作成・編集 | （編集）`GET /posts/{postId}` | `POST /uploads`、`POST /uploads/{id}/complete`、`POST /brigades/{id}/posts`、`PATCH /posts/{postId}` |
| 7. 旅団の設定 | `GET /brigades/{id}`、`GET /brigades/{id}/members`、`GET /brigades/{id}/invites` | `PATCH /brigades/{id}`、`POST /brigades/{id}/invites`、`POST …/invites/{id}/revoke`、`DELETE …/members/{userId}`、`POST /brigades/{id}/leave`、`DELETE /brigades/{id}` |
| 8. プロフィール | `GET /me` | `PATCH /me`、`POST /uploads`、`POST /auth/logout` |
| 9. 招待への参加 | `GET /invites/{inviteId}` | `POST /invites/{inviteId}/accept` |

## 6. 機能要件（FR）との対応

MVP の機能要件が、すべてどれかの API で満たせることを確かめた。

| FR | API |
|---|---|
| FR-AUTH-01 | `POST /auth/signup` |
| FR-AUTH-02 | `POST /auth/login`、`POST /auth/logout` |
| FR-AUTH-03 | `GET /me`、`PATCH /me`、`POST /uploads` |
| FR-AUTH-04、05 | `POST /auth/login`（1.2 節） |
| FR-TEAM-01 | `POST /brigades` |
| FR-TEAM-02 | `GET`／`POST /brigades/{id}/invites`、`POST …/invites/{inviteId}/revoke` |
| FR-TEAM-03 | `GET /invites/{inviteId}`、`POST /invites/{inviteId}/accept` |
| FR-TEAM-04 | `GET /brigades/{id}/members` |
| FR-TEAM-05 | `DELETE /brigades/{id}/members/{userId}`、`POST /brigades/{id}/leave` |
| FR-TEAM-06 | `PUT /brigades/{id}/topic`、`GET /brigades/{id}`（決めた人の名前。抜けた人なら出さない） |
| FR-TEAM-07 | `GET /brigades/{id}`（`topic.clearedBy`）、`POST /brigades/{id}/posts`（`topicCleared`） |
| FR-SITE-01 | `GET /sites`（絞り込みは画面） |
| FR-SITE-02 | `GET /sites/{siteId}` |
| FR-SITE-03 | `GET /sites`、`GET /sites/{siteId}`（`nameJa` が `null` なら `nameEn` を出す） |
| FR-SITE-04 | `GET /brigades/{id}/posts?siteId=…` |
| FR-POST-01 | `POST /uploads`、`POST /brigades/{id}/posts`（写真 1〜4 枚） |
| FR-POST-02 | `POST /brigades/{id}/posts`（料理名、メモ、作り方、参考 URL） |
| FR-POST-03 | `GET`／`PATCH`／`DELETE /posts/{postId}` |
| FR-POST-04 | `GET /brigades/{id}/posts` |
| FR-POST-05 | すべての旅団の API で、団員でなければ `404`（1.3 節） |
| FR-POST-06 | `POST /uploads`、`POST /uploads/{photoId}/complete`（種類とサイズ） |
| FR-MAP-01、02、04 | `GET /brigades/{id}/stamps` |
| FR-MAP-03 | `GET /brigades/{id}/posts?siteId=…`（ピンから遺産の投稿へ） |
| FR-MAP-05 | スタンプは投稿から計算する（[db-design.md](db-design.md) の 3.4 節） |

## 7. 決めたこと（2026-12-16）

[db-design.md](db-design.md) の 6 章（招待リンク、お題）に加えて、次の 1 つ。

3. **投稿の遺産は、あとから変えられない**。違う遺産を選んでしまったら、投稿を消して作り直す。変えられるようにすると、スタンプとお題クリアが、編集のたびに変わってわかりにくくなるため
