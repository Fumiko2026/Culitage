package com.culitage.support;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * テストデータの作成と掃除。SQL で直接入れるので、まだ作っていない API やサービスに依存しない。
 *
 * <p>必要なものだけをテストごとに作る。世界遺産と国は、マイグレーション（V2）で入っているものを使う
 * （例：688 古都京都、1110 マカオ歴史地区、668 アンコール）。
 */
public class TestData {

    /** 古都京都の文化財（日本） */
    public static final int KYOTO = 688;
    /** マカオ歴史地区（中国） */
    public static final int MACAO = 1110;
    /** アンコール（カンボジア） */
    public static final int ANGKOR = 668;

    private final JdbcClient jdbc;

    public TestData(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 世界遺産と国以外の全データを消す。旅団を消せば、団員・投稿・写真・招待リンクは連鎖で消える。 */
    public void clean() {
        jdbc.sql("DELETE FROM brigades").update();
        jdbc.sql("UPDATE users SET avatar_photo_id = NULL").update();
        jdbc.sql("DELETE FROM photos").update();
        jdbc.sql("DELETE FROM users").update();
        jdbc.sql("DELETE FROM spring_session").update(); // ログインのセッション（属性は連鎖で消える）
    }

    /** 表の行数（{@code table} はテストのコードで決めた名前だけを渡す） */
    public int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    public UUID user(String loginId) {
        return user(loginId, "表示名-" + loginId);
    }

    /** パスワードのハッシュは固定のダミー（ログインを通すテストは、Phase 7 で BCrypt のヘルパーを足す）。 */
    public UUID user(String loginId, String displayName) {
        return jdbc.sql("INSERT INTO users (login_id, password_hash, display_name) VALUES (?, 'hash', ?) RETURNING id")
                .params(loginId, displayName).query(UUID.class).single();
    }

    /** 旅団を作り、{@code leader} を団長にする。 */
    public UUID brigade(UUID leader) {
        return brigade(leader, "ごはん旅団");
    }

    public UUID brigade(UUID leader, String name) {
        UUID brigade = jdbc.sql("INSERT INTO brigades (name) VALUES (?) RETURNING id")
                .params(name).query(UUID.class).single();
        member(brigade, leader, "leader");
        return brigade;
    }

    /** 旅団の団員にする。{@code role} は {@code leader} または {@code member}。 */
    public void member(UUID brigade, UUID user, String role) {
        jdbc.sql("INSERT INTO brigade_members (brigade_id, user_id, role) VALUES (?, ?, ?)")
                .params(brigade, user, role).update();
    }

    public void member(UUID brigade, UUID user) {
        member(brigade, user, "member");
    }

    /** お題を決める。 */
    public void topic(UUID brigade, int siteId, UUID setBy, OffsetDateTime setAt) {
        jdbc.sql("UPDATE brigades SET topic_site_id = ?, topic_set_by = ?, topic_set_at = ? WHERE id = ?")
                .params(siteId, setBy, setAt, brigade).update();
    }

    /** ごはん投稿を作る。写真は作らない（{@link #photo} で足す）。 */
    public UUID post(UUID brigade, UUID author, int siteId, String dishName, OffsetDateTime createdAt) {
        return jdbc.sql("INSERT INTO posts (brigade_id, author_id, site_id, dish_name, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?) RETURNING id")
                .params(brigade, author, siteId, dishName, createdAt, createdAt).query(UUID.class).single();
    }

    public UUID post(UUID brigade, UUID author, int siteId, String dishName) {
        return post(brigade, author, siteId, dishName, OffsetDateTime.now());
    }

    /** 検証済みの料理の写真を、投稿の {@code position} 番目に付ける。 */
    public UUID photo(UUID post, UUID owner, int position) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO photos (id, owner_id, purpose, post_id, position, content_type, size_bytes, storage_key, "
                        + "verified_at) VALUES (?, ?, 'post', ?, ?, 'image/jpeg', 200000, ?, now())")
                .params(id, owner, post, position, "post/" + owner + "/" + id).update();
        return id;
    }

    /** 招待リンクを作る（7 日間有効）。 */
    public UUID invite(UUID brigade, UUID createdBy) {
        return jdbc.sql("INSERT INTO invites (brigade_id, created_by, expires_at) VALUES (?, ?, now() + interval '7 days') "
                        + "RETURNING id")
                .params(brigade, createdBy).query(UUID.class).single();
    }
}
