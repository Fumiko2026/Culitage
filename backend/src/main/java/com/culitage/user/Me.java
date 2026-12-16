package com.culitage.user;

import java.util.UUID;

/**
 * 自分の情報（OpenAPI の {@code Me}）。パスワードのハッシュは含めない。
 * {@code avatarUrl} は、アバター画像の署名付き URL（期限 15 分）。なければ null。
 */
public record Me(UUID id, String loginId, String displayName, String avatarUrl) {
}
