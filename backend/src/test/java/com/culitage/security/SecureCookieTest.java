package com.culitage.security;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.culitage.support.IntegrationTest;
import com.culitage.support.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** 本番（app.secure-cookies=true）では、HTTP で届いても Cookie に Secure が付く（docs/deploy-aws.md）。 */
@IntegrationTest
@TestPropertySource(properties = "app.secure-cookies=true")
class SecureCookieTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    @Test
    void セッションとCSRFのCookieにSecureが付く() throws Exception {
        data.clean();
        String csrf = mvc.perform(get("/api/csrf")).andReturn().getResponse().getHeader("Set-Cookie");
        assertThat(csrf).startsWith("XSRF-TOKEN=").contains("Secure");
        String session = mvc.perform(post("/api/auth/signup").with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"secure1\",\"password\":\"password123\",\"displayName\":\"せきゅあ\"}"))
                .andReturn().getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("SESSION=")).findFirst().orElseThrow();
        assertThat(session).contains("Secure").contains("HttpOnly");
    }
}
