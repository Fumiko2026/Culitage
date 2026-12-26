package com.culitage.invite;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.brigade.BrigadeAccess;
import com.culitage.brigade.BrigadeViews.BrigadeSummary;
import com.culitage.brigade.BrigadeViews.SiteRef;
import com.culitage.brigade.Role;
import com.culitage.guest.Guest;
import com.culitage.photo.PhotoUrls;
import com.culitage.user.UserSummary;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 招待リンク（FR-TEAM-02、03）。発行から 7 日間有効、回数の上限なし。無効にできるのは、発行した本人と団長。
 * 状態（有効、期限切れ、無効）は、日時から求める（docs/db-design.md）。
 */
@Service
class InviteService {

    static final Duration VALID_FOR = Duration.ofDays(7);

    record Invite(UUID id, UserSummary createdBy, OffsetDateTime createdAt, OffsetDateTime expiresAt, boolean canRevoke) {
    }

    record BrigadeInfo(UUID id, String name, int memberCount) {
    }

    record InvitePreview(String status, BrigadeInfo brigade, boolean alreadyMember) {
    }

    private final JdbcClient jdbc;
    private final BrigadeAccess access;
    private final PhotoUrls urls;

    InviteService(JdbcClient jdbc, BrigadeAccess access, PhotoUrls urls) {
        this.jdbc = jdbc;
        this.access = access;
        this.urls = urls;
    }

    private static final String SELECT = """
            SELECT i.id, i.created_at, i.expires_at, %s
              FROM invites i JOIN users u ON u.id = i.created_by
              %s
            """.formatted(PhotoUrls.userColumns("u", "ap", "creator"), PhotoUrls.avatarJoin("u", "ap"));

    /** 有効な招待リンク（新しい順）。期限切れと無効にしたものは含めない */
    List<Invite> listActive(UUID brigadeId, UUID userId) {
        Role role = access.requireMember(brigadeId, userId);
        return jdbc.sql(SELECT + " WHERE i.brigade_id = ? AND i.revoked_at IS NULL AND i.expires_at > now() "
                        + "ORDER BY i.created_at DESC, i.id")
                .param(brigadeId)
                .query((rs, row) -> {
                    UserSummary creator = urls.user(rs, "creator");
                    return new Invite(rs.getObject("id", UUID.class), creator,
                            rs.getObject("created_at", OffsetDateTime.class), rs.getObject("expires_at", OffsetDateTime.class),
                            role == Role.LEADER || creator.id().equals(userId));
                })
                .list();
    }

    @Transactional
    Invite create(UUID brigadeId, UUID userId) {
        access.requireMember(brigadeId, userId);
        Guest.forbid(userId);
        UUID id = jdbc.sql("INSERT INTO invites (brigade_id, created_by, expires_at) VALUES (?, ?, now() + ?::interval) "
                        + "RETURNING id")
                .params(brigadeId, userId, VALID_FOR.toDays() + " days").query(UUID.class).single();
        return jdbc.sql(SELECT + " WHERE i.id = ?").param(id)
                .query((rs, row) -> new Invite(id, urls.user(rs, "creator"),
                        rs.getObject("created_at", OffsetDateTime.class), rs.getObject("expires_at", OffsetDateTime.class), true))
                .single();
    }

    /** 無効にする。発行した本人と団長だけ（ほかの団員は 403）。ほかの旅団のリンクは 404。すでに無効なら何もしない */
    @Transactional
    void revoke(UUID brigadeId, UUID inviteId, UUID userId) {
        Role role = access.requireMember(brigadeId, userId);
        UUID creator = jdbc.sql("SELECT created_by FROM invites WHERE id = ? AND brigade_id = ?")
                .params(inviteId, brigadeId).query(UUID.class).optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
        if (role != Role.LEADER && !creator.equals(userId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "ほかの団員が発行したリンクは、団長だけが無効にできます");
        }
        jdbc.sql("UPDATE invites SET revoked_at = now() WHERE id = ? AND revoked_at IS NULL").param(inviteId).update();
    }

    private record Row(UUID brigadeId, String brigadeName, OffsetDateTime expiresAt, OffsetDateTime revokedAt,
            int memberCount, boolean alreadyMember) {

        String status() {
            if (revokedAt != null) {
                return "revoked";
            }
            return expiresAt.isAfter(OffsetDateTime.now()) ? "active" : "expired";
        }
    }

    private Row row(UUID inviteId, UUID userId) {
        return jdbc.sql("""
                SELECT b.id, b.name, i.expires_at, i.revoked_at,
                       (SELECT count(*) FROM brigade_members x WHERE x.brigade_id = b.id) AS member_count,
                       EXISTS (SELECT 1 FROM brigade_members x WHERE x.brigade_id = b.id AND x.user_id = ?) AS already
                  FROM invites i JOIN brigades b ON b.id = i.brigade_id
                 WHERE i.id = ?""")
                .params(userId, inviteId)
                .query((rs, n) -> new Row(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getObject("expires_at", OffsetDateTime.class), rs.getObject("revoked_at", OffsetDateTime.class),
                        rs.getInt("member_count"), rs.getBoolean("already")))
                .optional()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
    }

    /** 招待リンクを開いたとき。旅団名と団員数だけを返す（団員の名前や投稿は返さない） */
    InvitePreview preview(UUID inviteId, UUID userId) {
        Row r = row(inviteId, userId);
        return new InvitePreview(r.status(), new BrigadeInfo(r.brigadeId(), r.brigadeName(), r.memberCount()),
                r.alreadyMember());
    }

    /** 参加する。期限切れ・無効は 410、すでに団員なら 409 */
    @Transactional
    BrigadeSummary accept(UUID inviteId, UUID userId) {
        // 本物の旅団の投稿が、ゲストを使うすべての人に見えてしまうので、参加させない（NFR-03）
        Guest.forbid(userId);
        Row r = row(inviteId, userId);
        switch (r.status()) {
            case "revoked" -> throw new ApiException(ErrorCode.INVITE_REVOKED, null);
            case "expired" -> throw new ApiException(ErrorCode.INVITE_EXPIRED, null);
            default -> { }
        }
        if (r.alreadyMember()) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, null);
        }
        try {
            jdbc.sql("INSERT INTO brigade_members (brigade_id, user_id, role) VALUES (?, ?, 'member')")
                    .params(r.brigadeId(), userId).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, null); // 同時に 2 回押したとき
        }
        int stamps = jdbc.sql("SELECT count(DISTINCT site_id) FROM posts WHERE brigade_id = ?").param(r.brigadeId())
                .query(Integer.class).single();
        var topic = jdbc.sql("""
                SELECT s.id, s.name_ja, s.name_en FROM brigades b JOIN sites s ON s.id = b.topic_site_id WHERE b.id = ?""")
                .param(r.brigadeId())
                .query((rs, n) -> new SiteRef(rs.getInt("id"), rs.getString("name_ja"),
                        rs.getString("name_en")))
                .optional().orElse(null);
        return new BrigadeSummary(r.brigadeId(), r.brigadeName(), Role.MEMBER, r.memberCount() + 1, stamps, topic);
    }
}
