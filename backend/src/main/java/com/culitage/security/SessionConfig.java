package com.culitage.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

/**
 * セッション Cookie（SESSION）の設定。docs/api-design.md の 1.2 節。
 * HttpOnly（JS から読めない）、SameSite=Lax。Secure は指定せず、HTTPS のリクエストのときに自動で付く
 * （ALB の背後では、{@code server.forward-headers-strategy=framework} で X-Forwarded-Proto を見て判定する）。
 */
@Configuration
class SessionConfig {

    @Bean
    CookieSerializer cookieSerializer(
            @org.springframework.beans.factory.annotation.Value("${app.secure-cookies:false}") boolean secureCookies) {
        DefaultCookieSerializer serializer = new DefaultCookieSerializer();
        serializer.setCookieName("SESSION");
        serializer.setCookiePath("/");
        serializer.setUseHttpOnlyCookie(true);
        serializer.setSameSite("Lax");
        if (secureCookies) {
            // 本番は CloudFront（HTTPS）から HTTP で届くので、Secure を自動で判定できない。設定で必ず付ける（docs/deploy-aws.md）
            serializer.setUseSecureCookie(true);
        }
        return serializer;
    }
}
