package com.culitage.security;

import java.util.function.Supplier;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

/**
 * SPA（JS が Cookie の値を読んで、ヘッダーで送る）向けの CSRF トークンの扱い。Spring Security のドキュメントの形。
 * Cookie には元の値が入り、ヘッダー（X-XSRF-TOKEN）の値は、そのまま照合する。
 */
final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {

    private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        // レスポンスに含める値は、BREACH 攻撃への対策として XOR でマスクされる
        xor.handle(request, response, csrfToken);
        // 遅延読み込みのトークンを、ここで読み込む（Cookie に書き込まれるように）
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String header = request.getHeader(csrfToken.getHeaderName());
        // ヘッダーで来た値は、Cookie の元の値のまま。フォームのマスク済みの値は、XOR で戻す
        return (StringUtils.hasText(header) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
    }
}
