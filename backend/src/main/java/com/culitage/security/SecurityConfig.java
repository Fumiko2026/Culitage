package com.culitage.security;

import com.culitage.api.ErrorCode;
import com.culitage.api.Problems;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * 認証・CSRF の設定（docs/api-design.md の 1.2〜1.4 節）。
 *
 * <ul>
 *   <li>セッション Cookie（Spring Session JDBC）。ログインとログアウトは、画面から JSON で呼ぶ API（Phase 7 の認証）で行う
 *   <li>CSRF：Cookie（XSRF-TOKEN）の値を、ヘッダー（X-XSRF-TOKEN）で送る。状態を変える API は、無いと 403（CSRF_INVALID）
 *   <li>エラーは、ログインしていなければ 401（UNAUTHENTICATED）、権限がなければ 403（FORBIDDEN）の Problem Details
 * </ul>
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper mapper, SecurityContextRepository contextRepository,
            @org.springframework.beans.factory.annotation.Value("${app.secure-cookies:false}") boolean secureCookies)
            throws Exception {
        http
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository(secureCookies))
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                // 標準のフォームログインと Basic 認証は使わない
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .requestCache(cache -> cache.disable())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) ->
                                write(mapper, response, Problems.of(ErrorCode.UNAUTHENTICATED, null)))
                        .accessDeniedHandler((request, response, e) -> write(mapper, response,
                                e instanceof CsrfException
                                        ? Problems.of(ErrorCode.CSRF_INVALID, null)
                                        : Problems.of(ErrorCode.FORBIDDEN, null))))
                .headers(Customizer.withDefaults());
        return http.build();
    }

    /** CSRF トークンの Cookie（XSRF-TOKEN）。JS が読んでヘッダーで送るので HttpOnly にしない（Secure は HTTPS のとき自動）。認証の Cookie ではない */
    private static CookieCsrfTokenRepository csrfRepository(boolean secure) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        if (secure) {
            // 本番は CloudFront（HTTPS）から HTTP で届くので、Secure を自動で判定できない。設定で必ず付ける
            repository.setCookieCustomizer(cookie -> cookie.secure(true));
        }
        return repository;
    }

    /** 認証の保存先。セッション（Spring Session JDBC）。ログイン API が {@link SessionLogin} で保存する */
    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(
                new RequestAttributeSecurityContextRepository(), new HttpSessionSecurityContextRepository());
    }

    /** パスワードは BCrypt でハッシュ化する（NFR-02）。平文は保存もログ出力もしない。 */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    private static void write(ObjectMapper mapper, HttpServletResponse response, ProblemDetail problem)
            throws IOException {
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getWriter(), problem);
    }
}
