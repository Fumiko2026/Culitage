package com.culitage.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import com.culitage.security.AppUser;
import java.util.List;
import java.util.UUID;
import jakarta.servlet.http.Cookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * 権限のテストで、「その人としてログイン済み」のリクエストを作る。
 *
 * <pre>{@code
 * mvc.perform(delete("/api/brigades/{id}/members/{uid}", brigade, target).with(as(member)))
 *         .andExpect(status().isForbidden());
 * mvc.perform(get("/api/me"))                       // 未ログイン
 *         .andExpect(status().isUnauthorized());
 * }</pre>
 *
 * <p>ログイン API を通さずに、セッションの認証だけを作る（ログインの API 自体のテストは、別に書く）。
 * 状態を変える API のために、CSRF トークン（ヘッダー）も付ける。CSRF の拒否を確かめるときは {@link #asWithoutCsrf} を使う。
 */
public final class TestAuth {

    private TestAuth() {
    }

    /** ログイン済み（ユーザー ID は {@code userId}）で、CSRF トークンも付ける。 */
    public static RequestPostProcessor as(UUID userId) {
        RequestPostProcessor auth = asWithoutCsrf(userId);
        RequestPostProcessor csrf = anonymousWithCsrf();
        return request -> csrf.postProcessRequest(auth.postProcessRequest(request));
    }

    /** ログイン済み。CSRF トークンは付けない。 */
    public static RequestPostProcessor asWithoutCsrf(UUID userId) {
        AppUser principal = new AppUser(userId, "user-" + userId.toString().substring(0, 8));
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    /** 未ログインで、CSRF トークンだけ付ける（ログイン前の API の呼び出し用）。 */
    public static RequestPostProcessor anonymousWithCsrf() {
        // 本物の流れと同じ：Cookie（XSRF-TOKEN）と、同じ値のヘッダー（X-XSRF-TOKEN）を付ける
        return request -> {
            String token = UUID.randomUUID().toString();
            // すでに付いている Cookie（セッションなど）を消さずに、足す
            Cookie[] existing = request.getCookies() == null ? new Cookie[0] : request.getCookies();
            Cookie[] all = java.util.Arrays.copyOf(existing, existing.length + 1);
            all[existing.length] = new Cookie("XSRF-TOKEN", token);
            request.setCookies(all);
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }
}
