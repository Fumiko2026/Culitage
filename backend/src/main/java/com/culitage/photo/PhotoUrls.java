package com.culitage.photo;

import com.culitage.storage.ObjectStorage;
import com.culitage.user.UserSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 写真とアバターを見るための、署名付きの GET の URL（期限 15 分。docs/api-design.md の 4.2 節）。
 * URL を返すのは、その写真を見てよい人（投稿なら団員）に応答を返すときだけ。
 */
@Component
public class PhotoUrls {

    public static final Duration TTL = Duration.ofMinutes(15);

    private final ObjectStorage storage;

    PhotoUrls(ObjectStorage storage) {
        this.storage = storage;
    }

    /** 署名付き URL。キーがなければ null */
    public String url(String storageKey, String contentType) {
        return storageKey == null ? null : storage.presignGet(storageKey, contentType, TTL).toString();
    }

    /** 行から、アバターの URL つきのユーザーの要約を作る。{@code prefix} は列名の頭（例：author → author_id、author_name） */
    public UserSummary user(ResultSet rs, String prefix) throws SQLException {
        UUID id = rs.getObject(prefix + "_id", UUID.class);
        if (id == null) {
            return null;
        }
        return new UserSummary(id, rs.getString(prefix + "_name"),
                url(rs.getString(prefix + "_avatar_key"), rs.getString(prefix + "_avatar_type")));
    }

    /** {@link #user} に合わせた列（{@code alias} はユーザーの表の別名、{@code photoAlias} はアバターの写真の表の別名） */
    public static String userColumns(String alias, String photoAlias, String prefix) {
        return "%1$s.id AS %3$s_id, %1$s.display_name AS %3$s_name, %2$s.storage_key AS %3$s_avatar_key, %2$s.content_type AS %3$s_avatar_type"
                .formatted(alias, photoAlias, prefix);
    }

    /** {@link #userColumns} に合わせた結合 */
    public static String avatarJoin(String alias, String photoAlias) {
        return "LEFT JOIN photos %2$s ON %2$s.id = %1$s.avatar_photo_id".formatted(alias, photoAlias);
    }
}
