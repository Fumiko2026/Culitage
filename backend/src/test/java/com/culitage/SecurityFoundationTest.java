package com.culitage;

import static com.culitage.support.TestAuth.as;
import static com.culitage.support.TestAuth.asWithoutCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.api.ApiException;
import com.culitage.api.ErrorCode;
import com.culitage.security.AppUser;
import com.culitage.support.IntegrationTest;
import com.culitage.support.OpenApiContract;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 認証・CSRF・エラー形式の土台のテスト。権限のテスト（401 / 403 / 404 の区別、CSRF）の書き方の見本を兼ねる。
 * 確認用のコントローラー（{@code /api/_probe}）は、このテストの中だけにある。
 */
@IntegrationTest
@Import(SecurityFoundationTest.Probe.class)
class SecurityFoundationTest {

    @Autowired
    MockMvc mvc;

    @TestConfiguration
    static class Probe {
        @Bean
        ProbeController probeController() {
            return new ProbeController();
        }
    }

    @RestController
    static class ProbeController {
        @GetMapping("/api/_probe")
        Map<String, String> me(@AuthenticationPrincipal AppUser user) {
            return Map.of("id", user.id().toString());
        }

        @PostMapping("/api/_probe")
        Map<String, String> change(@AuthenticationPrincipal AppUser user) {
            return Map.of("id", user.id().toString());
        }

        @GetMapping("/api/_probe/forbidden")
        void forbidden() {
            throw new ApiException(ErrorCode.FORBIDDEN, "団員には許可されていません");
        }

        @GetMapping("/api/_probe/error")
        void error() {
            throw new IllegalStateException("内部の事情（クライアントには見せない）");
        }
    }

    // ---- 認証（401）

    @Test
    void 未ログインは401で_Problem_Detailsを返す() throws Exception {
        MvcResult r = mvc.perform(get("/api/_probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.status").value(401))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/me"); // 401 の形が、定義に合う
    }

    @Test
    void 存在しないAPIも_未ログインなら404ではなく401() throws Exception {
        // 存在の有無を、未ログインの人に教えない
        mvc.perform(get("/api/no-such-endpoint")).andExpect(status().isUnauthorized());
    }

    @Test
    void ログイン済みなら通り_認証の主体を受け取れる() throws Exception {
        UUID alice = UUID.randomUUID();
        mvc.perform(get("/api/_probe").with(as(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alice.toString()));
    }

    // ---- 権限（403）・存在しない（404）・想定外（500）

    @Test
    void ApiExceptionは_codeつきの403になる() throws Exception {
        MvcResult r = mvc.perform(get("/api/_probe/forbidden").with(as(UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.detail").value("団員には許可されていません"))
                .andReturn();
        OpenApiContract.assertConforms(r, "delete", "/brigades/{brigadeId}/members/{userId}");
    }

    @Test
    void 存在しないAPIは_ログイン済みなら404のProblem() throws Exception {
        MvcResult r = mvc.perform(get("/api/no-such-endpoint").with(as(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andReturn();
        OpenApiContract.assertSchema("Problem", r.getResponse().getContentAsString());
    }

    @Test
    void 想定外の例外は_内容を見せない500になる() throws Exception {
        MvcResult r = mvc.perform(get("/api/_probe/error").with(as(UUID.randomUUID())))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andReturn();
        String body = r.getResponse().getContentAsString();
        assertThat(body).doesNotContain("内部の事情").doesNotContain("IllegalStateException").doesNotContain("at com.culitage");
        OpenApiContract.assertSchema("Problem", body);
    }

    // ---- CSRF

    @Test
    void 状態を変えるAPIは_CSRFトークンがないと403() throws Exception {
        MvcResult r = mvc.perform(post("/api/_probe").with(asWithoutCsrf(UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"))
                .andReturn();
        OpenApiContract.assertSchema("Problem", r.getResponse().getContentAsString());
    }

    @Test
    void CSRFトークンがあれば通る() throws Exception {
        mvc.perform(post("/api/_probe").with(as(UUID.randomUUID()))).andExpect(status().isOk());
    }

    @Test
    void CSRFトークンは_Cookieで受け取り_ヘッダーで送る() throws Exception {
        // 1. トークンを発行する（JS から読める Cookie）
        MvcResult issued = mvc.perform(get("/api/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        OpenApiContract.assertConforms(issued, "get", "/csrf");
        String setCookie = issued.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).startsWith("XSRF-TOKEN=").doesNotContain("HttpOnly"); // JS から読める
        Cookie xsrf = new Cookie("XSRF-TOKEN", setCookie.substring("XSRF-TOKEN=".length(), setCookie.indexOf(';')));
        UUID alice = UUID.randomUUID();

        // 2. Cookie の値を、ヘッダー（X-XSRF-TOKEN）で送ると通る
        mvc.perform(post("/api/_probe").with(asWithoutCsrf(alice)).cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk());
        // 3. 違う値、ヘッダーなしは拒否される
        mvc.perform(post("/api/_probe").with(asWithoutCsrf(alice)).cookie(xsrf).header("X-XSRF-TOKEN", "別の値"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(post("/api/_probe").with(asWithoutCsrf(alice)).cookie(xsrf))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    // ---- 契約（OpenAPI との一致）

    @Test
    void エラーコードは_OpenAPIのenumと一致する() {
        List<String> inCode = java.util.Arrays.stream(ErrorCode.values()).map(Enum::name).sorted().toList();
        List<String> inSpec = new java.util.ArrayList<>();
        OpenApiContract.document().at("/components/schemas/Problem/properties/code/enum")
                .forEach(n -> inSpec.add(n.asString()));
        assertThat(inCode).isEqualTo(inSpec.stream().sorted().toList());
    }

    @Test
    void Problemの形は_OpenAPIに合う() throws Exception {
        // 契約テストの仕組みが、合わないものを検出できること（必須の code がない）
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> OpenApiContract.assertSchema("Problem", "{\"type\":\"x\",\"title\":\"t\",\"status\":400}"))
                .isInstanceOf(AssertionError.class);
    }
}
