package com.culitage.brigade;

import com.culitage.brigade.BrigadeViews.Brigade;
import com.culitage.brigade.BrigadeViews.BrigadeSummary;
import com.culitage.brigade.BrigadeViews.Member;
import com.culitage.brigade.BrigadeViews.PostRef;
import com.culitage.brigade.BrigadeViews.SiteRef;
import com.culitage.brigade.BrigadeViews.Topic;
import com.culitage.photo.PhotoUrls;
import com.culitage.user.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BrigadeRepository {

    private final JdbcClient jdbc;
    private final PhotoUrls urls;

    BrigadeRepository(JdbcClient jdbc, PhotoUrls urls) {
        this.jdbc = jdbc;
        this.urls = urls;
    }

    private static SiteRef site(ResultSet rs, String prefix) throws SQLException {
        int id = rs.getInt(prefix + "_id");
        return rs.wasNull() ? null : new SiteRef(id, rs.getString(prefix + "_name_ja"), rs.getString(prefix + "_name_en"));
    }

    /** 自分の旅団の一覧（参加した順）。スタンプ数は投稿から数える（docs/db-design.md の 3.4 節） */
    List<BrigadeSummary> listFor(UUID userId) {
        return jdbc.sql("""
                SELECT b.id, b.name, m.role,
                       (SELECT count(*) FROM brigade_members x WHERE x.brigade_id = b.id) AS member_count,
                       (SELECT count(DISTINCT p.site_id) FROM posts p WHERE p.brigade_id = b.id) AS stamp_count,
                       s.id AS topic_id, s.name_ja AS topic_name_ja, s.name_en AS topic_name_en
                  FROM brigade_members m
                  JOIN brigades b ON b.id = m.brigade_id
                  LEFT JOIN sites s ON s.id = b.topic_site_id
                 WHERE m.user_id = ?
                 ORDER BY m.joined_at, b.id""")
                .param(userId)
                .query((rs, row) -> new BrigadeSummary(rs.getObject("id", UUID.class), rs.getString("name"),
                        Role.of(rs.getString("role")), rs.getInt("member_count"), rs.getInt("stamp_count"),
                        site(rs, "topic")))
                .list();
    }

    /** 旅団を作り、作った人を団長にする（呼ぶ側でトランザクションにする） */
    UUID create(String name, UUID leaderId) {
        UUID id = jdbc.sql("INSERT INTO brigades (name) VALUES (?) RETURNING id").param(name).query(UUID.class).single();
        jdbc.sql("INSERT INTO brigade_members (brigade_id, user_id, role) VALUES (?, ?, 'leader')")
                .params(id, leaderId).update();
        return id;
    }

    /** 旅団（{@code myRole} は呼ぶ側が確かめた役割） */
    Optional<Brigade> find(UUID brigadeId, Role myRole) {
        return jdbc.sql("""
                SELECT b.id, b.name, b.created_at, b.topic_set_at,
                       (SELECT count(*) FROM brigade_members x WHERE x.brigade_id = b.id) AS member_count,
                       s.id AS topic_id, s.name_ja AS topic_name_ja, s.name_en AS topic_name_en,
                       %s
                  FROM brigades b
                  LEFT JOIN sites s ON s.id = b.topic_site_id
                  LEFT JOIN users u ON u.id = b.topic_set_by
                  %s
                 WHERE b.id = ?""".formatted(PhotoUrls.userColumns("u", "ap", "setter"), PhotoUrls.avatarJoin("u", "ap")))
                .param(brigadeId)
                .query((rs, row) -> {
                    SiteRef topicSite = site(rs, "topic");
                    Topic topic = topicSite == null ? null : new Topic(topicSite,
                            urls.user(rs, "setter"),
                            rs.getObject("topic_set_at", OffsetDateTime.class), null);
                    return new Brigade(rs.getObject("id", UUID.class), rs.getString("name"), myRole,
                            rs.getInt("member_count"), rs.getObject("created_at", OffsetDateTime.class), topic);
                })
                .optional()
                .map(b -> b.topic() == null ? b : withClear(b));
    }

    /** お題クリア：お題を決めた後の、お題の遺産への最初の投稿（docs/db-design.md の 3.3 節） */
    private Brigade withClear(Brigade b) {
        PostRef cleared = jdbc.sql("""
                SELECT p.id, p.dish_name, p.created_at, %s
                  FROM brigades b
                  JOIN posts p ON p.brigade_id = b.id AND p.site_id = b.topic_site_id AND p.created_at >= b.topic_set_at
                  JOIN users u ON u.id = p.author_id
                  %s
                 WHERE b.id = ?
                 ORDER BY p.created_at, p.id
                 LIMIT 1""".formatted(PhotoUrls.userColumns("u", "ap", "author"), PhotoUrls.avatarJoin("u", "ap")))
                .param(b.id())
                .query((rs, row) -> new PostRef(rs.getObject("id", UUID.class), rs.getString("dish_name"),
                        urls.user(rs, "author"),
                        rs.getObject("created_at", OffsetDateTime.class)))
                .optional().orElse(null);
        Topic t = b.topic();
        return new Brigade(b.id(), b.name(), b.myRole(), b.memberCount(), b.createdAt(),
                new Topic(t.site(), t.setBy(), t.setAt(), cleared));
    }

    /** お題を決める（決めた人と、いまの日時を記録する。FR-TEAM-06） */
    void setTopic(UUID brigadeId, int siteId, UUID setBy) {
        jdbc.sql("UPDATE brigades SET topic_site_id = ?, topic_set_by = ?, topic_set_at = now() WHERE id = ?")
                .params(siteId, setBy, brigadeId).update();
    }

    void rename(UUID brigadeId, String name) {
        jdbc.sql("UPDATE brigades SET name = ? WHERE id = ?").params(name, brigadeId).update();
    }

    /** 旅団を消す。団員・投稿・写真の行・招待リンクは、外部キーで連鎖して消える */
    void delete(UUID brigadeId) {
        jdbc.sql("DELETE FROM brigades WHERE id = ?").param(brigadeId).update();
    }

    /** 団員の一覧（団長が先、ほかは参加した順） */
    List<Member> members(UUID brigadeId) {
        return jdbc.sql("""
                SELECT %s, m.role, m.joined_at
                  FROM brigade_members m JOIN users u ON u.id = m.user_id
                  %s
                 WHERE m.brigade_id = ?
                 ORDER BY m.role = 'leader' DESC, m.joined_at, u.id""".formatted(
                        PhotoUrls.userColumns("u", "ap", "member"), PhotoUrls.avatarJoin("u", "ap")))
                .param(brigadeId)
                .query((rs, row) -> new Member(urls.user(rs, "member"),
                        Role.of(rs.getString("role")), rs.getObject("joined_at", OffsetDateTime.class)))
                .list();
    }

    Optional<Role> roleOf(UUID brigadeId, UUID userId) {
        return jdbc.sql("SELECT role FROM brigade_members WHERE brigade_id = ? AND user_id = ?")
                .params(brigadeId, userId).query(String.class).optional().map(Role::of);
    }

    /** 団員の行を消す。その人の、この旅団への投稿・写真の行・招待リンクは、外部キーで連鎖して消える（FR-TEAM-05） */
    void removeMember(UUID brigadeId, UUID userId) {
        jdbc.sql("DELETE FROM brigade_members WHERE brigade_id = ? AND user_id = ?").params(brigadeId, userId).update();
    }
}
