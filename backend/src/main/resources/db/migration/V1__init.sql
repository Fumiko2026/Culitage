-- Culitage（世界遺産ごはん旅団）の初期スキーマ。設計の意図は docs/db-design.md を参照。
-- 主キーは UUID v7（PostgreSQL 18 の uuidv7()）。時間順に並ぶので、インデックスとタイムラインの並びに向く。
-- 招待リンクだけは、推測されにくさを優先して gen_random_uuid()（UUID v4、122 ビットの乱数）を使う。
-- 世界遺産と国のデータは V2 で入れる（tools/heritage/make_migration.py で作る）。

-- ---------------------------------------------------------------- 世界遺産・国（Wikidata、Natural Earth）

-- 国。地図の色塗り（Natural Earth）とつなぐため、ISO 3166-1 の 3 文字のコードを主キーにする
CREATE TABLE countries (
    code      char(3) PRIMARY KEY,
    name_ja   text NOT NULL,
    name_en   text NOT NULL,
    continent text NOT NULL,                                 -- Natural Earth の CONTINENT（英語のまま）。バッジ（Phase 9）に使う
    CONSTRAINT countries_code_format CHECK (code ~ '^[A-Z]{3}$'),
    CONSTRAINT countries_continent CHECK (continent IN (
        'Africa', 'Antarctica', 'Asia', 'Europe', 'North America', 'Oceania',
        'Seven seas (open ocean)', 'South America'))
);

-- 世界遺産。主キーはユネスコの登録番号（公式ページ https://whc.unesco.org/en/list/{id} の番号）
CREATE TABLE sites (
    id               integer PRIMARY KEY,
    wikidata_qid     text     NOT NULL UNIQUE,
    name_ja          text,                                   -- ない遺産は英語名で表示する（FR-SITE-03）
    name_en          text     NOT NULL,
    latitude         double precision,                       -- ない遺産（23 件）はピンを立てない
    longitude        double precision,
    inscribed_year   smallint,
    category         text,                                   -- 登録基準から決める。決められない遺産（4 件）は NULL
    wikipedia_ja_url text,
    wikipedia_en_url text,
    CONSTRAINT sites_id_positive CHECK (id > 0),
    CONSTRAINT sites_wikidata_qid_format CHECK (wikidata_qid ~ '^Q[0-9]+$'),
    CONSTRAINT sites_name_en_not_blank CHECK (char_length(name_en) > 0),
    CONSTRAINT sites_location CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)),
    CONSTRAINT sites_inscribed_year CHECK (inscribed_year BETWEEN 1978 AND 2100),
    CONSTRAINT sites_category CHECK (category IN ('cultural', 'natural', 'mixed')),
    CONSTRAINT sites_wikipedia_urls CHECK (
        (wikipedia_ja_url IS NULL OR wikipedia_ja_url LIKE 'https://ja.wikipedia.org/wiki/%')
        AND (wikipedia_en_url IS NULL OR wikipedia_en_url LIKE 'https://en.wikipedia.org/wiki/%'))
);

-- 遺産と国（国境をまたぐ遺産は複数の行になる）
CREATE TABLE site_countries (
    site_id      integer NOT NULL REFERENCES sites (id) ON DELETE CASCADE,
    country_code char(3) NOT NULL REFERENCES countries (code),
    PRIMARY KEY (site_id, country_code)
);

CREATE INDEX site_countries_country_idx ON site_countries (country_code);

-- ---------------------------------------------------------------- ユーザー

CREATE TABLE users (
    id              uuid PRIMARY KEY DEFAULT uuidv7(),
    login_id        text        NOT NULL,
    password_hash   text        NOT NULL,                    -- BCrypt。平文は保存しない（NFR-02）
    display_name    text        NOT NULL,
    avatar_photo_id uuid,                                    -- photos への外部キー（photos を作った後で足す）
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT users_login_id_format CHECK (login_id ~ '^[A-Za-z0-9_]{3,20}$'),
    CONSTRAINT users_display_name_length CHECK (char_length(btrim(display_name)) BETWEEN 1 AND 20)
);

-- ユーザーID は、大文字小文字を区別せず一意にする
CREATE UNIQUE INDEX users_login_id_lower_key ON users (lower(login_id));

-- ---------------------------------------------------------------- 旅団・団員・招待リンク

CREATE TABLE brigades (
    id            uuid PRIMARY KEY DEFAULT uuidv7(),
    name          text        NOT NULL,
    -- お題（FR-TEAM-06）。1 つだけなので、旅団の行に持つ
    topic_site_id integer REFERENCES sites (id),
    topic_set_by  uuid,                                      -- 決めた人。抜けたら NULL（外部キーは団員の表を作った後で足す）
    topic_set_at  timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT brigades_name_length CHECK (char_length(btrim(name)) BETWEEN 1 AND 30),
    -- お題の遺産と決めた日時は、そろって入るか、そろって空
    CONSTRAINT brigades_topic_complete CHECK ((topic_site_id IS NULL) = (topic_set_at IS NULL))
);

CREATE TABLE brigade_members (
    brigade_id uuid        NOT NULL REFERENCES brigades (id) ON DELETE CASCADE,
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role       text        NOT NULL,
    joined_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (brigade_id, user_id),
    CONSTRAINT brigade_members_role CHECK (role IN ('leader', 'member'))
);

-- 団長は、旅団に 1 人だけ
CREATE UNIQUE INDEX brigade_members_one_leader ON brigade_members (brigade_id) WHERE role = 'leader';
-- 自分が所属する旅団の一覧
CREATE INDEX brigade_members_user_idx ON brigade_members (user_id);

-- お題を決めた人は、その旅団の団員。抜けた・キックされたら、決めた人だけを空にする（お題は残す。2026-12-16 決定）
ALTER TABLE brigades
    ADD CONSTRAINT brigades_topic_set_by_fk FOREIGN KEY (id, topic_set_by)
        REFERENCES brigade_members (brigade_id, user_id) ON DELETE SET NULL (topic_set_by);

-- 招待リンク（FR-TEAM-02）。発行から 7 日間有効、回数の上限なし。状態は日時から求める
CREATE TABLE invites (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),   -- URL に載る。推測されにくい乱数
    brigade_id uuid        NOT NULL,
    created_by uuid        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    -- 発行した人が旅団を抜けた・キックされたら、その人のリンクも消える
    FOREIGN KEY (brigade_id, created_by) REFERENCES brigade_members (brigade_id, user_id) ON DELETE CASCADE,
    CONSTRAINT invites_expires_after_created CHECK (expires_at > created_at)
);

CREATE INDEX invites_brigade_idx ON invites (brigade_id);

-- ---------------------------------------------------------------- ごはん投稿・写真

CREATE TABLE posts (
    id            uuid PRIMARY KEY DEFAULT uuidv7(),
    brigade_id    uuid        NOT NULL,
    author_id     uuid        NOT NULL,
    site_id       integer     NOT NULL REFERENCES sites (id),
    dish_name     text        NOT NULL,
    memo          text        NOT NULL DEFAULT '',
    recipe        text        NOT NULL DEFAULT '',
    reference_url text,
    created_at    timestamptz NOT NULL DEFAULT now(),
    updated_at    timestamptz NOT NULL DEFAULT now(),
    -- 投稿した人が旅団を抜けた・キックされたら、その旅団への投稿も消える（FR-TEAM-05）
    FOREIGN KEY (brigade_id, author_id) REFERENCES brigade_members (brigade_id, user_id) ON DELETE CASCADE,
    CONSTRAINT posts_dish_name_length CHECK (char_length(btrim(dish_name)) BETWEEN 1 AND 60),
    CONSTRAINT posts_memo_length CHECK (char_length(memo) <= 300),
    CONSTRAINT posts_recipe_length CHECK (char_length(recipe) <= 3000),
    -- 参考にしたレシピは、http／https のリンクだけ（本文は載せない。FR-POST-02）
    CONSTRAINT posts_reference_url CHECK (
        reference_url IS NULL OR (reference_url ~ '^https?://' AND char_length(reference_url) <= 2000))
);

-- タイムライン（新しい順。ID は UUID v7 で時刻順）
CREATE INDEX posts_brigade_idx ON posts (brigade_id, id);
-- スタンプ、遺産ごとの投稿、お題クリア
CREATE INDEX posts_brigade_site_idx ON posts (brigade_id, site_id, id);
-- 抜けた団員の投稿の連鎖削除
CREATE INDEX posts_brigade_author_idx ON posts (brigade_id, author_id);

-- 写真。料理の写真（post）とアバター（avatar）の両方。ファイル本体は S3 にあり、ここにはキーを持つ
CREATE TABLE photos (
    id           uuid PRIMARY KEY DEFAULT uuidv7(),
    owner_id     uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,  -- アップロードした人
    purpose      text        NOT NULL,
    post_id      uuid REFERENCES posts (id) ON DELETE CASCADE,                -- 投稿に付けるまでは NULL
    position     smallint,                                                     -- 投稿の中の順番（1〜4）
    content_type text        NOT NULL,
    size_bytes   bigint      NOT NULL,
    storage_key  text        NOT NULL UNIQUE,
    verified_at  timestamptz,                                                  -- 先頭バイトを確かめた時刻。NULL は未検証
    created_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT photos_purpose CHECK (purpose IN ('post', 'avatar')),
    -- JPEG／PNG／WebP、10MB まで（FR-POST-06）
    CONSTRAINT photos_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT photos_size CHECK (size_bytes BETWEEN 1 AND 10485760),
    CONSTRAINT photos_position_range CHECK (position BETWEEN 1 AND 4),
    -- 投稿に付いているときだけ、順番がある
    CONSTRAINT photos_position_with_post CHECK ((post_id IS NULL) = (position IS NULL)),
    -- 投稿に付けられるのは、料理の写真で、検証済みのものだけ
    CONSTRAINT photos_post_requires_verified CHECK (
        post_id IS NULL OR (purpose = 'post' AND verified_at IS NOT NULL)),
    -- 投稿の中で順番が重ならない。並べ替えで一時的に重なるので、確かめるのはコミットのとき
    CONSTRAINT photos_post_position_key UNIQUE (post_id, position) DEFERRABLE INITIALLY DEFERRED
);

-- 掃除の対象（投稿に使われないままの料理の写真）
CREATE INDEX photos_orphan_idx ON photos (created_at) WHERE post_id IS NULL AND purpose = 'post';

ALTER TABLE users
    ADD CONSTRAINT users_avatar_photo_fk FOREIGN KEY (avatar_photo_id) REFERENCES photos (id) ON DELETE SET NULL;

-- ---------------------------------------------------------------- セッション
-- Spring Session（JDBC）のテーブル。spring-session-jdbc の schema-postgresql.sql と同じ
-- （Spring 側の自動作成は使わず、Flyway で管理する：spring.session.jdbc.initialize-schema=never）
CREATE TABLE spring_session (
    primary_id            char(36) NOT NULL,
    session_id            char(36) NOT NULL,
    creation_time         bigint   NOT NULL,
    last_access_time      bigint   NOT NULL,
    max_inactive_interval int      NOT NULL,
    expiry_time           bigint   NOT NULL,
    principal_name        varchar(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);

CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id char(36)     NOT NULL,
    attribute_name     varchar(200) NOT NULL,
    attribute_bytes    bytea        NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session (primary_id) ON DELETE CASCADE
);
