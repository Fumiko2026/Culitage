package com.culitage.brigade;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 旅団の権限の確認（docs/api-design.md の 1.3 節）。リクエストのたびに DB で確かめる。
 * 団員でなければ 404（旅団があることを教えない）、団員だが権限がなければ 403。
 */
@Component
public class BrigadeAccess {

    private final JdbcClient jdbc;

    BrigadeAccess(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 団員なら役割を返す。団員でなければ（旅団がなくても）404。 */
    public Role requireMember(UUID brigadeId, UUID userId) {
        return jdbc.sql("SELECT role FROM brigade_members WHERE brigade_id = ? AND user_id = ?")
                .params(brigadeId, userId).query(String.class).optional()
                .map(Role::of)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, null));
    }

    /** 団長でなければ、403（団員でなければ 404）。 */
    public void requireLeader(UUID brigadeId, UUID userId) {
        if (requireMember(brigadeId, userId) != Role.LEADER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "団長だけができます");
        }
    }
}
