-- スキーマの確認（Phase 5）。V1、V2 を入れた空の DB で動かす。失敗すると ASSERT のエラーで止まる。
-- 結果は docs/db-design.md の 5 章。Phase 6 で、同じ内容を Java のテスト（Testcontainers）に移す。
--
--   psql -v ON_ERROR_STOP=1 -f tools/db/schema-check.sql
--
-- すべて 1 つのトランザクションの中で行い、最後に ROLLBACK する（データは残らない）。

BEGIN;

-- ---------------------------------------------------------------- 1. 世界遺産のデータ
DO $$
BEGIN
    ASSERT (SELECT count(*) FROM sites) = 1273, '世界遺産は 1,273 件';
    ASSERT (SELECT count(*) FROM countries) = 175, '国は 175 か国';
    ASSERT (SELECT count(*) FROM site_countries) = 1389, '遺産と国は 1,389 行';
    ASSERT (SELECT count(*) FROM sites WHERE name_ja IS NOT NULL) = 943, '日本語名は 943 件';
    ASSERT (SELECT count(*) FROM sites WHERE latitude IS NULL) = 23, '緯度経度なしは 23 件';
    ASSERT (SELECT name_ja FROM countries WHERE code = 'JPN') = '日本', '日本の国名';
    ASSERT (SELECT count(*) FROM sites s WHERE NOT EXISTS (SELECT 1 FROM site_countries c WHERE c.site_id = s.id)) = 0,
        'すべての遺産に国がある';
END $$;

-- ---------------------------------------------------------------- 2. テスト用のデータ
-- ユーザー：demo（団長）、kenta、yuto（団員）。旅団：ごはん旅団
INSERT INTO users (id, login_id, password_hash, display_name) VALUES
    ('00000000-0000-7000-8000-000000000001', 'demo',  '$2a$10$x', 'デモ'),
    ('00000000-0000-7000-8000-000000000002', 'kenta', '$2a$10$x', 'けんた'),
    ('00000000-0000-7000-8000-000000000003', 'yuto',  '$2a$10$x', 'ゆうと');
INSERT INTO brigades (id, name) VALUES ('00000000-0000-7000-8000-0000000000b1', 'ごはん旅団');
INSERT INTO brigade_members (brigade_id, user_id, role) VALUES
    ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000001', 'leader'),
    ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000002', 'member'),
    ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000003', 'member');

-- 制約の違反を確かめる関数（文を実行し、指定した制約で失敗することを確かめる）
CREATE FUNCTION pg_temp.expect_violation(sql text, constraint_name text) RETURNS void AS $$
DECLARE
    actual text;
BEGIN
    BEGIN
        EXECUTE sql;
    EXCEPTION WHEN integrity_constraint_violation OR check_violation OR unique_violation OR foreign_key_violation
                   OR not_null_violation THEN
        GET STACKED DIAGNOSTICS actual = CONSTRAINT_NAME;
        IF actual IS DISTINCT FROM constraint_name THEN
            RAISE EXCEPTION '制約 % で失敗するはずが、% で失敗した: %', constraint_name, actual, sql;
        END IF;
        RETURN;
    END;
    RAISE EXCEPTION '制約 % で失敗するはずが、成功した: %', constraint_name, sql;
END $$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------- 3. 制約
SELECT pg_temp.expect_violation(
    $q$INSERT INTO users (login_id, password_hash, display_name) VALUES ('DEMO', 'x', 'だれか')$q$,
    'users_login_id_lower_key');                                       -- 大文字小文字を区別せず一意
SELECT pg_temp.expect_violation(
    $q$INSERT INTO users (login_id, password_hash, display_name) VALUES ('a-b', 'x', 'だれか')$q$,
    'users_login_id_format');
SELECT pg_temp.expect_violation(
    $q$INSERT INTO users (login_id, password_hash, display_name) VALUES ('long_name', 'x', repeat('あ', 21))$q$,
    'users_display_name_length');
SELECT pg_temp.expect_violation(
    $q$INSERT INTO brigades (name) VALUES ('   ')$q$, 'brigades_name_length');
SELECT pg_temp.expect_violation(
    $q$UPDATE brigade_members SET role = 'leader'
       WHERE user_id = '00000000-0000-7000-8000-000000000002'$q$, 'brigade_members_one_leader');
SELECT pg_temp.expect_violation(
    $q$UPDATE brigades SET topic_site_id = 1110$q$, 'brigades_topic_complete');   -- 日時がない
SELECT pg_temp.expect_violation(
    $q$INSERT INTO posts (brigade_id, author_id, site_id, dish_name)
       VALUES ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000001', 999999, 'x')$q$,
    'posts_site_id_fkey');                                             -- ない遺産
SELECT pg_temp.expect_violation(
    $q$INSERT INTO posts (brigade_id, author_id, site_id, dish_name, reference_url)
       VALUES ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000001', 1110, 'x',
               'javascript:alert(1)')$q$,
    'posts_reference_url');
SELECT pg_temp.expect_violation(
    $q$INSERT INTO posts (brigade_id, author_id, site_id, dish_name)
       VALUES ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000001', 1110,
               repeat('あ', 61))$q$,
    'posts_dish_name_length');

SELECT pg_temp.expect_violation(
    $q$UPDATE brigades SET topic_site_id = 1110, topic_set_at = now(),
                          topic_set_by = '00000000-0000-7000-8000-000000000009'$q$,
    'brigades_topic_set_by_fk');                                       -- 団員でない人はお題を決められない
-- 団員でない人は投稿できない（旅団と投稿した人の組が、団員の表にない）
INSERT INTO users (id, login_id, password_hash, display_name)
    VALUES ('00000000-0000-7000-8000-000000000009', 'outsider', 'x', 'そと');
SELECT pg_temp.expect_violation(
    $q$INSERT INTO posts (brigade_id, author_id, site_id, dish_name)
       VALUES ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000009', 1110, 'x')$q$,
    'posts_brigade_id_author_id_fkey');

-- 写真
SELECT pg_temp.expect_violation(
    $q$INSERT INTO photos (owner_id, purpose, content_type, size_bytes, storage_key)
       VALUES ('00000000-0000-7000-8000-000000000001', 'post', 'image/svg+xml', 10, 'k-svg')$q$,
    'photos_content_type');
SELECT pg_temp.expect_violation(
    $q$INSERT INTO photos (owner_id, purpose, content_type, size_bytes, storage_key)
       VALUES ('00000000-0000-7000-8000-000000000001', 'post', 'image/jpeg', 10485761, 'k-big')$q$,
    'photos_size');

-- ---------------------------------------------------------------- 4. 投稿・お題・スタンプ
-- お題：マカオ歴史地区（1110）を、kenta が決めた
UPDATE brigades SET topic_site_id = 1110, topic_set_by = '00000000-0000-7000-8000-000000000002',
                    topic_set_at = '2026-12-10T00:00:00Z'
 WHERE id = '00000000-0000-7000-8000-0000000000b1';

-- 投稿：demo が古都京都（688）とマカオ（1110、お題を決める前）、yuto がマカオ（お題の後）とアンコール（668）
INSERT INTO posts (id, brigade_id, author_id, site_id, dish_name, created_at) VALUES
    ('00000000-0000-7000-8000-0000000000a1', '00000000-0000-7000-8000-0000000000b1',
     '00000000-0000-7000-8000-000000000001', 688,  '湯豆腐',       '2026-12-01T00:00:00Z'),
    ('00000000-0000-7000-8000-0000000000a2', '00000000-0000-7000-8000-0000000000b1',
     '00000000-0000-7000-8000-000000000001', 1110, 'エッグタルト', '2026-12-05T00:00:00Z'),
    ('00000000-0000-7000-8000-0000000000a3', '00000000-0000-7000-8000-0000000000b1',
     '00000000-0000-7000-8000-000000000003', 1110, 'ポルトガル風チキン', '2026-12-11T00:00:00Z'),
    ('00000000-0000-7000-8000-0000000000a4', '00000000-0000-7000-8000-0000000000b1',
     '00000000-0000-7000-8000-000000000003', 668,  'アモック',     '2026-12-12T00:00:00Z');

-- 写真：yuto のマカオの投稿に 2 枚。並べ替え（1 と 2 の入れ替え）は、コミットのときに重なっていなければよい
INSERT INTO photos (id, owner_id, purpose, post_id, position, content_type, size_bytes, storage_key, verified_at) VALUES
    ('00000000-0000-7000-8000-0000000000f1', '00000000-0000-7000-8000-000000000003', 'post',
     '00000000-0000-7000-8000-0000000000a3', 1, 'image/jpeg', 200000, 'posts/f1', now()),
    ('00000000-0000-7000-8000-0000000000f2', '00000000-0000-7000-8000-000000000003', 'post',
     '00000000-0000-7000-8000-0000000000a3', 2, 'image/jpeg', 200000, 'posts/f2', now());
UPDATE photos SET position = 2 WHERE id = '00000000-0000-7000-8000-0000000000f1';
UPDATE photos SET position = 1 WHERE id = '00000000-0000-7000-8000-0000000000f2';
SET CONSTRAINTS photos_post_position_key IMMEDIATE;   -- ここで重なりを確かめる（重なっていればエラー）
SET CONSTRAINTS photos_post_position_key DEFERRED;

-- 未検証の写真は、投稿に付けられない
INSERT INTO photos (id, owner_id, purpose, content_type, size_bytes, storage_key) VALUES
    ('00000000-0000-7000-8000-0000000000f3', '00000000-0000-7000-8000-000000000003', 'post', 'image/png', 100, 'posts/f3');
SELECT pg_temp.expect_violation(
    $q$UPDATE photos SET post_id = '00000000-0000-7000-8000-0000000000a3', position = 3
       WHERE id = '00000000-0000-7000-8000-0000000000f3'$q$,
    'photos_post_requires_verified');

-- スタンプ（FR-MAP-01、FR-MAP-04）：旅団の投稿にある遺産と、その国
CREATE TEMP VIEW stamp_check AS
SELECT p.site_id, min(p.created_at) AS first_posted_at, count(*) AS post_count
  FROM posts p
 WHERE p.brigade_id = '00000000-0000-7000-8000-0000000000b1'
 GROUP BY p.site_id;

DO $$
BEGIN
    ASSERT (SELECT count(*) FROM stamp_check) = 3, 'スタンプは 3 つ（京都、マカオ、アンコール）';
    ASSERT (SELECT count(DISTINCT sc.country_code) FROM stamp_check s JOIN site_countries sc USING (site_id)) = 3,
        '色が付く国は 3 か国（日本、中国、カンボジア）';
END $$;

-- お題クリア（FR-TEAM-07）：お題を決めた後の、お題の遺産への最初の投稿。決める前の demo のエッグタルトは数えない
DO $$
BEGIN
    ASSERT (SELECT p.dish_name
              FROM brigades b
              JOIN posts p ON p.brigade_id = b.id AND p.site_id = b.topic_site_id AND p.created_at >= b.topic_set_at
             WHERE b.id = '00000000-0000-7000-8000-0000000000b1'
             ORDER BY p.created_at, p.id
             LIMIT 1) = 'ポルトガル風チキン', 'お題クリアは yuto のポルトガル風チキン';
END $$;

-- 招待リンク：kenta と yuto が発行
INSERT INTO invites (brigade_id, created_by, expires_at) VALUES
    ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000002', now() + interval '7 days'),
    ('00000000-0000-7000-8000-0000000000b1', '00000000-0000-7000-8000-000000000003', now() + interval '7 days');

-- ---------------------------------------------------------------- 5. キック（FR-TEAM-05）
-- yuto をキックすると、yuto の投稿・写真・招待リンクが消え、マカオとアンコールのスタンプが減る
DELETE FROM brigade_members
 WHERE brigade_id = '00000000-0000-7000-8000-0000000000b1' AND user_id = '00000000-0000-7000-8000-000000000003';

DO $$
BEGIN
    ASSERT (SELECT count(*) FROM posts WHERE author_id = '00000000-0000-7000-8000-000000000003') = 0, 'yuto の投稿は消えた';
    ASSERT (SELECT count(*) FROM photos WHERE post_id IS NOT NULL) = 0, 'yuto の投稿の写真の行も消えた';
    ASSERT (SELECT count(*) FROM invites) = 1, 'yuto の招待リンクは消え、kenta の分は残る';
    ASSERT (SELECT count(*) FROM stamp_check) = 2, 'スタンプは 2 つ（京都、マカオ。マカオは demo の投稿が残る）';
    ASSERT (SELECT count(*) FROM users WHERE login_id = 'yuto') = 1, 'ユーザーとしては残る';
END $$;

-- お題を決めた kenta が抜けると、お題は残り、決めた人だけが空になる
DELETE FROM brigade_members
 WHERE brigade_id = '00000000-0000-7000-8000-0000000000b1' AND user_id = '00000000-0000-7000-8000-000000000002';
DO $$
BEGIN
    ASSERT (SELECT topic_site_id FROM brigades WHERE id = '00000000-0000-7000-8000-0000000000b1') = 1110, 'お題は残る';
    ASSERT (SELECT topic_set_by FROM brigades WHERE id = '00000000-0000-7000-8000-0000000000b1') IS NULL,
        '決めた人は空になる';
    ASSERT (SELECT count(*) FROM invites) = 0, 'kenta の招待リンクも消えた';
END $$;

-- ---------------------------------------------------------------- 6. 旅団の削除
DELETE FROM brigades WHERE id = '00000000-0000-7000-8000-0000000000b1';
DO $$
BEGIN
    ASSERT (SELECT count(*) FROM brigade_members) = 0, '団員の行も消えた';
    ASSERT (SELECT count(*) FROM posts) = 0, '投稿も消えた';
    ASSERT (SELECT count(*) FROM users) = 4, 'ユーザーは残る';
END $$;

\echo 'schema-check: すべて OK'

ROLLBACK;
