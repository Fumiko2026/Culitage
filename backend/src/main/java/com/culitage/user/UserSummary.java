package com.culitage.user;

import java.util.UUID;

/**
 * ほかの人に見せるユーザーの情報（OpenAPI の {@code UserSummary}）。ユーザー ID（ログインに使う ID）は含めない。
 * {@code avatarUrl} は、アバター画像の署名付き URL（期限 15 分）。作るのは {@code PhotoUrls.user}。
 */
public record UserSummary(UUID id, String displayName, String avatarUrl) {
}
