package com.culitage.user;

import java.util.UUID;

/**
 * ほかの人に見せるユーザーの情報（OpenAPI の {@code UserSummary}）。ユーザー ID（ログインに使う ID）は含めない。
 * {@code avatarUrl} は、写真のアップロード（Phase 7 の手順 4）までは、いつも null。
 */
public record UserSummary(UUID id, String displayName, String avatarUrl) {

    public static UserSummary of(UUID id, String displayName) {
        return id == null ? null : new UserSummary(id, displayName, null);
    }
}
