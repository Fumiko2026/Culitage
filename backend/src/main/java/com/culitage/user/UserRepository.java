package com.culitage.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    /** ログイン用。パスワードのハッシュを含むので、この外には出さない。 */
    public record Credentials(UUID id, String loginId, String passwordHash) {
    }

    private static final String COLUMNS = "id, login_id, display_name";

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Me me(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Me(rs.getObject("id", UUID.class), rs.getString("login_id"), rs.getString("display_name"), null);
    }

    public Optional<Me> findById(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE id = ?").param(id).query(UserRepository::me).optional();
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
        return jdbc.sql("INSERT INTO users (login_id, password_hash, display_name) VALUES (?, ?, ?) RETURNING " + COLUMNS)
                .params(loginId, passwordHash, displayName).query(UserRepository::me).single();
    }

    public Me updateDisplayName(UUID id, String displayName) {
        return jdbc.sql("UPDATE users SET display_name = ?, updated_at = now() WHERE id = ? RETURNING " + COLUMNS)
                .params(displayName, id).query(UserRepository::me).single();
    }
}
