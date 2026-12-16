package com.culitage.security;

import java.util.UUID;
import org.springframework.security.core.AuthenticatedPrincipal;

/**
 * ログイン中のユーザー（認証の主体）。セッションに保存される。
 * 旅団での役割（団長・団員）は、ここに持たず、リクエストのたびに DB で確かめる
 * （キックがすぐ効くように。docs/api-design.md の 1.3 節）。
 */
public record AppUser(UUID id, String loginId) implements AuthenticatedPrincipal, java.io.Serializable {

    @Override
    public String getName() {
        return id.toString();
    }
}
