package com.culitage.user;

import com.culitage.photo.PhotoUrls;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    /** ログイン用。パスワードのハッシュを含むので、この外には出さない。 */
    public record Credentials(UUID id, String loginId, String passwordHash) {
    }

    private final JdbcClient jdbc;
    private final PhotoUrls urls;

    public UserRepository(JdbcClient jdbc, PhotoUrls urls) {
        this.jdbc = jdbc;
        this.urls = urls;
    }

    private Me me(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Me(rs.getObject("id", UUID.class), rs.getString("login_id"), rs.getString("display_name"),
                urls.url(rs.getString("avatar_key"), rs.getString("avatar_type")));
    }

    public Optional<Me> findById(UUID id) {
        return jdbc.sql("""
                SELECT u.id, u.login_id, u.display_name, ap.storage_key AS avatar_key, ap.content_type AS avatar_type
                  FROM users u LEFT JOIN photos ap ON ap.id = u.avatar_photo_id
                 WHERE u.id = ?""").param(id).query(this::me).optional();
    }

    /** いまのアバターの写真の ID（なければ空） */
    public Optional<UUID> avatarPhotoId(UUID id) {
        return jdbc.sql("SELECT avatar_photo_id FROM users WHERE id = ?").param(id).query(UUID.class).optional()
                .filter(java.util.Objects::nonNull);
    }

    public void updateAvatar(UUID id, UUID photoId) {
        jdbc.sql("UPDATE users SET avatar_photo_id = ?, updated_at = now() WHERE id = ?").params(photoId, id).update();
    }

    /** ユーザー ID は、大文字小文字を区別せずに探す。 */
    public Optional<Credentials> findCredentials(String loginId) {
        return jdbc.sql("SELECT id, login_id, password_hash FROM users WHERE lower(login_id) = lower(?)")
                .param(loginId)
                .query((rs, row) -> new Credentials(rs.getObject("id", UUID.class), rs.getString("login_id"),
                        rs.getString("password_hash")))
                .optional();
    }

    public boolean existsByLoginId(String loginId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM users WHERE lower(login_id) = lower(?))")
                .param(loginId).query(Boolean.class).single();
    }

    /** 登録する。ユーザー ID が重複したら {@code DuplicateKeyException}。 */
    public Me insert(String loginId, String passwordHash, String displayName) {
        UUID id = jdbc.sql("INSERT INTO users (login_id, password_hash, display_name) VALUES (?, ?, ?) RETURNING id")
                .params(loginId, passwordHash, displayName).query(UUID.class).single();
        return findById(id).orElseThrow();
    }

    public void updateDisplayName(UUID id, String displayName) {
        jdbc.sql("UPDATE users SET display_name = ?, updated_at = now() WHERE id = ?").params(displayName, id).update();
    }
}
