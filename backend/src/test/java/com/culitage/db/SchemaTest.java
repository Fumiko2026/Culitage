package com.culitage.db;

import static com.culitage.support.TestData.ANGKOR;
import static com.culitage.support.TestData.KYOTO;
import static com.culitage.support.TestData.MACAO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.culitage.support.IntegrationTest;
import com.culitage.support.TestData;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Flyway のマイグレーション（V1、V2）で作られるスキーマの確認。docs/db-design.md の 5 章。
 * 世界遺産のデータ、制約、キックと旅団の削除の連鎖、スタンプとお題クリアの計算を確かめる。
 */
@IntegrationTest
class SchemaTest {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestData data;

    UUID demo;
    UUID kenta;
    UUID yuto;
    UUID brigade;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo");
        kenta = data.user("kenta");
        yuto = data.user("yuto");
        brigade = data.brigade(demo);
        data.member(brigade, kenta);
        data.member(brigade, yuto);
    }

    private int count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Integer.class).single();
    }

    // ---- 世界遺産のデータ（V2）

    @Test
    void すべてのテーブルが作られる() {
        Set<String> tables = Set.copyOf(jdbc.sql(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")
                .query(String.class).list());
        assertThat(tables).contains("countries", "sites", "site_countries", "users", "brigades", "brigade_members",
                "invites", "posts", "photos", "spring_session", "spring_session_attributes");
    }

    @Test
    void 世界遺産と国のデータが入っている() {
        assertThat(count("SELECT count(*) FROM sites")).isEqualTo(1273);
        assertThat(count("SELECT count(*) FROM countries")).isEqualTo(175);
        assertThat(count("SELECT count(*) FROM site_countries")).isEqualTo(1389);
        assertThat(count("SELECT count(*) FROM sites WHERE name_ja IS NOT NULL")).isEqualTo(943);
        assertThat(count("SELECT count(*) FROM sites WHERE latitude IS NULL")).isEqualTo(23);
        assertThat(count("SELECT count(*) FROM sites s WHERE NOT EXISTS "
                + "(SELECT 1 FROM site_countries c WHERE c.site_id = s.id)")).isZero();
        assertThat(jdbc.sql("SELECT name_ja FROM countries WHERE code = 'JPN'").query(String.class).single())
                .isEqualTo("日本");
    }

    // ---- 制約

    @Test
    void ユーザーIDは大文字小文字を区別せず一意で_形式も守られる() {
        assertThatThrownBy(() -> data.user("DEMO")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> data.user("a-b")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> data.user("ab")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> data.user("long_name", "あ".repeat(21)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 旅団名は空白だけにできない() {
        assertThatThrownBy(() -> data.brigade(demo, "   ")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 団長は旅団に1人だけ() {
        assertThatThrownBy(() -> jdbc.sql("UPDATE brigade_members SET role = 'leader' WHERE user_id = ?")
                .params(kenta).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void お題の遺産と日時はそろう_決めた人は団員だけ() {
        assertThatThrownBy(() -> jdbc.sql("UPDATE brigades SET topic_site_id = ? WHERE id = ?")
                .params(MACAO, brigade).update()).isInstanceOf(DataIntegrityViolationException.class);
        UUID outsider = data.user("outsider");
        assertThatThrownBy(() -> data.topic(brigade, MACAO, outsider, OffsetDateTime.now()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 投稿の制約() {
        // ない遺産
        assertThatThrownBy(() -> data.post(brigade, demo, 999_999, "x"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // 料理名は 60 文字まで
        assertThatThrownBy(() -> data.post(brigade, demo, MACAO, "あ".repeat(61)))
                .isInstanceOf(DataIntegrityViolationException.class);
        // 団員でない人は投稿できない
        UUID outsider = data.user("outsider");
        assertThatThrownBy(() -> data.post(brigade, outsider, MACAO, "x"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // 参考 URL は http／https だけ
        UUID post = data.post(brigade, demo, MACAO, "エッグタルト");
        assertThatThrownBy(() -> jdbc.sql("UPDATE posts SET reference_url = 'javascript:alert(1)' WHERE id = ?")
                .params(post).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 写真の制約() {
        String insert = "INSERT INTO photos (owner_id, purpose, content_type, size_bytes, storage_key) VALUES (?, 'post', ?, ?, ?)";
        // SVG と、10MB を超える写真は入らない
        assertThatThrownBy(() -> jdbc.sql(insert).params(demo, "image/svg+xml", 10, "k1").update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.sql(insert).params(demo, "image/jpeg", 10_485_761, "k2").update())
                .isInstanceOf(DataIntegrityViolationException.class);
        // 未検証の写真は、投稿に付けられない
        UUID post = data.post(brigade, demo, MACAO, "エッグタルト");
        UUID unverified = jdbc.sql(insert + " RETURNING id").params(demo, "image/png", 100, "k3")
                .query(UUID.class).single();
        assertThatThrownBy(() -> jdbc.sql("UPDATE photos SET post_id = ?, position = 1 WHERE id = ?")
                .params(post, unverified).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 写真の順番は入れ替えられる() {
        UUID post = data.post(brigade, yuto, MACAO, "ポルトガル風チキン");
        UUID first = data.photo(post, yuto, 1);
        UUID second = data.photo(post, yuto, 2);
        // 1 文で入れ替えても、順番の重なりはコミットのときに確かめるので通る
        jdbc.sql("UPDATE photos SET position = CASE id WHEN ? THEN 2 ELSE 1 END WHERE post_id = ?")
                .params(first, post).update();
        assertThat(jdbc.sql("SELECT position FROM photos WHERE id = ?").params(second).query(Integer.class).single())
                .isEqualTo(1);
    }

    // ---- スタンプ・お題クリア・キック

    /** スタンプ（旅団の投稿がある遺産）の数。docs/db-design.md の 3.4 節 */
    private int stamps() {
        return count("SELECT count(DISTINCT site_id) FROM posts WHERE brigade_id = ?", brigade);
    }

    /** 色が付く国の数 */
    private int countries() {
        return count("SELECT count(DISTINCT sc.country_code) FROM posts p JOIN site_countries sc USING (site_id) "
                + "WHERE p.brigade_id = ?", brigade);
    }

    /** お題クリアの料理名（docs/db-design.md の 3.3 節）。まだなら null */
    private String topicClearDish() {
        return jdbc.sql("""
                SELECT p.dish_name FROM brigades b
                  JOIN posts p ON p.brigade_id = b.id AND p.site_id = b.topic_site_id AND p.created_at >= b.topic_set_at
                 WHERE b.id = ? ORDER BY p.created_at, p.id LIMIT 1""")
                .params(brigade).query(String.class).optional().orElse(null);
    }

    @Test
    void スタンプとお題クリアは投稿から計算する_キックで消える() {
        OffsetDateTime topicSetAt = OffsetDateTime.parse("2026-12-10T00:00:00Z");
        data.topic(brigade, MACAO, kenta, topicSetAt);
        data.post(brigade, demo, KYOTO, "湯豆腐", topicSetAt.minusDays(9));
        data.post(brigade, demo, MACAO, "エッグタルト", topicSetAt.minusDays(5)); // お題を決める前
        UUID chicken = data.post(brigade, yuto, MACAO, "ポルトガル風チキン", topicSetAt.plusDays(1));
        data.post(brigade, yuto, ANGKOR, "アモック", topicSetAt.plusDays(2));
        data.photo(chicken, yuto, 1);
        data.invite(brigade, yuto);
        data.invite(brigade, kenta);

        assertThat(stamps()).isEqualTo(3); // 京都、マカオ、アンコール
        assertThat(countries()).isEqualTo(3); // 日本、中国、カンボジア
        assertThat(topicClearDish()).isEqualTo("ポルトガル風チキン"); // お題を決める前のエッグタルトではない

        // yuto をキックすると、yuto の投稿・写真・招待リンクが消える。ユーザーとしては残る
        jdbc.sql("DELETE FROM brigade_members WHERE brigade_id = ? AND user_id = ?").params(brigade, yuto).update();
        assertThat(count("SELECT count(*) FROM posts WHERE author_id = ?", yuto)).isZero();
        assertThat(count("SELECT count(*) FROM photos")).isZero();
        assertThat(count("SELECT count(*) FROM invites WHERE created_by = ?", yuto)).isZero();
        assertThat(count("SELECT count(*) FROM users WHERE id = ?", yuto)).isEqualTo(1);
        assertThat(stamps()).isEqualTo(2); // マカオは demo の投稿が残る
        assertThat(topicClearDish()).isNull(); // クリアした投稿が消えた

        // お題を決めた kenta が抜けると、お題は残り、決めた人だけが空になる（2026-12-16 決定）
        jdbc.sql("DELETE FROM brigade_members WHERE brigade_id = ? AND user_id = ?").params(brigade, kenta).update();
        assertThat(jdbc.sql("SELECT topic_site_id FROM brigades WHERE id = ?").params(brigade).query(Integer.class)
                .single()).isEqualTo(MACAO);
        assertThat(count("SELECT count(*) FROM brigades WHERE id = ? AND topic_set_by IS NULL", brigade)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM invites")).isZero();
    }

    @Test
    void 旅団を消すと_団員と投稿も消え_ユーザーは残る() {
        UUID post = data.post(brigade, demo, KYOTO, "湯豆腐");
        data.photo(post, demo, 1);
        data.topic(brigade, KYOTO, demo, OffsetDateTime.now());
        jdbc.sql("DELETE FROM brigades WHERE id = ?").params(brigade).update();
        assertThat(count("SELECT count(*) FROM brigade_members")).isZero();
        assertThat(count("SELECT count(*) FROM posts")).isZero();
        assertThat(count("SELECT count(*) FROM photos")).isZero();
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(3);
    }
}
