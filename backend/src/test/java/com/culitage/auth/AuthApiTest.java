package com.culitage.auth;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static com.culitage.support.TestAuth.asWithoutCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.support.IntegrationTest;
import com.culitage.support.OpenApiContract;
import com.culitage.support.TestData;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 認証とプロフィール（FR-AUTH-01〜03）。許可と拒否、OpenAPI との一致を確かめる。 */
@IntegrationTest
class AuthApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired JdbcClient jdbc;
    @Autowired LoginAttempts attempts;

    @BeforeEach
    void clean() {
        data.clean();
        attempts.clear(); // ログインの失敗の記録はメモリにあるので、テストごとに消す
    }

    static String signupBody(String loginId, String password, String displayName) {
        return "{\"loginId\":\"%s\",\"password\":\"%s\",\"displayName\":\"%s\"}".formatted(loginId, password, displayName);
    }

    MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body).with(anonymousWithCsrf());
    }

    /** レスポンスで発行されたセッション Cookie（Spring Session。値は実際に DB（spring_session）に保存される）。なければ null */
    static Cookie sessionCookie(MvcResult r) {
        return r.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("SESSION="))
                .map(h -> new Cookie("SESSION", h.substring("SESSION=".length(), h.indexOf(';'))))
                .reduce((first, second) -> second) // 同じ応答に複数あれば、最後のものが有効
                .orElse(null);
    }

    static String setCookieHeader(MvcResult r) {
        return r.getResponse().getHeaders("Set-Cookie").stream().filter(h -> h.startsWith("SESSION=")).findFirst().orElse("");
    }

    // ---- 新規登録

    @Test
    void 登録するとログイン済みになり_パスワードはBCryptで保存される() throws Exception {
        MvcResult r = mvc.perform(json(post("/api/auth/signup"), signupBody("alice", "password123", "アリス")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loginId").value("alice"))
                .andExpect(jsonPath("$.displayName").value("アリス"))
                .andExpect(jsonPath("$.avatarUrl").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/auth/signup");

        // 平文で保存しない。BCrypt のハッシュ
        String hash = jdbc.sql("SELECT password_hash FROM users WHERE login_id = 'alice'").query(String.class).single();
        assertThat(hash).startsWith("$2").doesNotContain("password123");
        // セッション Cookie が発行される（HttpOnly、SameSite=Lax）。そのセッションで /api/me が使える
        assertThat(setCookieHeader(r)).contains("HttpOnly").contains("SameSite=Lax").doesNotContain("Secure"); // http なので Secure は付かない
        mvc.perform(get("/api/me").cookie(sessionCookie(r)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.loginId").value("alice"));
    }

    @Test
    void 登録の入力が正しくないと400で_項目ごとのエラーを返す() throws Exception {
        MvcResult r = mvc.perform(json(post("/api/auth/signup"), signupBody("a b", "short", "   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/auth/signup");
        assertThat(r.getResponse().getContentAsString()).contains("loginId").contains("password").contains("displayName");
        assertThat(data.count("users")).isZero();
    }

    @Test
    void パスワードは72バイトまで() throws Exception {
        mvc.perform(json(post("/api/auth/signup"), signupBody("alice", "a".repeat(73), "アリス")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/auth/signup"), signupBody("bob", "あ".repeat(25), "ボブ"))) // 75 バイト
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/auth/signup"), signupBody("carol", "a".repeat(72), "キャロル")))
                .andExpect(status().isCreated());
    }

    @Test
    void ユーザーIDは大文字小文字を区別せず_重複すると409() throws Exception {
        data.user("Alice");
        MvcResult r = mvc.perform(json(post("/api/auth/signup"), signupBody("alice", "password123", "別人")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOGIN_ID_TAKEN"))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/auth/signup");
    }

    @Test
    void CSRFトークンがない登録は403() throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupBody("alice", "password123", "アリス")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    // ---- ログイン・ログアウト

    void registered(String loginId, String password) throws Exception {
        mvc.perform(json(post("/api/auth/signup"), signupBody(loginId, password, "表示名"))).andExpect(status().isCreated());
    }

    @Test
    void ログインできる_セッションが発行される() throws Exception {
        registered("alice", "password123");
        MvcResult r = mvc.perform(json(post("/api/auth/login"), "{\"loginId\":\"ALICE\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loginId").value("alice"))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/auth/login");
        assertThat(sessionCookie(r)).isNotNull();
        assertThat(data.count("spring_session")).isEqualTo(2); // 登録のときと、ログインのときの 2 つ。DB に保存されている
        mvc.perform(get("/api/me").cookie(sessionCookie(r))).andExpect(status().isOk());
    }

    @Test
    void ユーザーが無い場合も_パスワードが違う場合も_同じ401() throws Exception {
        registered("alice", "password123");
        MvcResult wrongPassword = mvc.perform(json(post("/api/auth/login"), "{\"loginId\":\"alice\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS")).andReturn();
        MvcResult noUser = mvc.perform(json(post("/api/auth/login"), "{\"loginId\":\"nobody\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS")).andReturn();
        OpenApiContract.assertConforms(wrongPassword, "post", "/auth/login");
        // 応答の本文が同じ（ユーザーの存在を教えない）
        assertThat(noUser.getResponse().getContentAsString()).isEqualTo(wrongPassword.getResponse().getContentAsString());
        // 失敗したログインで、セッションは作られない
        assertThat(sessionCookie(wrongPassword)).isNull();
        assertThat(data.count("spring_session")).isEqualTo(1); // 登録のときの 1 つだけ。失敗したログインでは増えない
    }

    @Test
    void 再ログインでセッションIDが発行し直され_古いセッションは使えない() throws Exception {
        registered("alice", "password123");
        String body = "{\"loginId\":\"alice\",\"password\":\"password123\"}";
        MvcResult first = mvc.perform(json(post("/api/auth/login"), body)).andExpect(status().isOk()).andReturn();
        Cookie old = sessionCookie(first);

        // すでにセッションがある状態でログインすると、セッション ID が変わる（セッション固定攻撃への対策）
        MvcResult second = mvc.perform(json(post("/api/auth/login").cookie(old), body)).andExpect(status().isOk()).andReturn();
        Cookie fresh = sessionCookie(second);

        assertThat(fresh).isNotNull();
        assertThat(fresh.getValue()).isNotEqualTo(old.getValue());
        mvc.perform(get("/api/me").cookie(old)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").cookie(fresh)).andExpect(status().isOk());
    }

    @Test
    void ログアウトするとセッションが無効になる() throws Exception {
        registered("alice", "password123");
        MvcResult login = mvc.perform(json(post("/api/auth/login"), "{\"loginId\":\"alice\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn();
        Cookie session = sessionCookie(login);
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isOk());

        MvcResult logout = mvc.perform(post("/api/auth/logout").cookie(session).with(anonymousWithCsrf()))
                .andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(logout, "post", "/auth/logout");

        // 同じ Cookie では、もう使えない（サーバー側で破棄されている）
        mvc.perform(get("/api/me").cookie(session)).andExpect(status().isUnauthorized());
        assertThat(data.count("spring_session")).isEqualTo(1); // 登録のときのセッションだけ残る（ログアウトした分は消えた）
    }

    @Test
    void 未ログインのログアウトは401() throws Exception {
        mvc.perform(post("/api/auth/logout").with(anonymousWithCsrf())).andExpect(status().isUnauthorized());
    }

    // ---- ログインの試行回数の制限（総当たり対策）

    MvcResult login(String loginId, String password) throws Exception {
        return mvc.perform(json(post("/api/auth/login"), "{\"loginId\":\"%s\",\"password\":\"%s\"}".formatted(loginId, password)))
                .andReturn();
    }

    @Test
    void 失敗が5回続くと_正しいパスワードでも429になり_ほかのユーザーには影響しない() throws Exception {
        mvc.perform(json(post("/api/auth/signup"), signupBody("alice", "password123", "アリス"))).andExpect(status().isCreated());
        mvc.perform(json(post("/api/auth/signup"), signupBody("bob", "password123", "ボブ"))).andExpect(status().isCreated());
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            assertThat(login("alice", "wrong-" + i).getResponse().getStatus()).isEqualTo(401);
        }
        MvcResult blocked = login("ALICE", "password123"); // 大文字小文字は区別しない
        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(blocked.getResponse().getContentAsString()).contains("TOO_MANY_ATTEMPTS");
        assertThat(sessionCookie(blocked)).isNull();
        OpenApiContract.assertConforms(blocked, "post", "/auth/login");
        assertThat(login("bob", "password123").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void 存在しないユーザーIDも同じように止める() throws Exception {
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            login("nobody", "x");
        }
        assertThat(login("nobody", "x").getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void 成功すると_失敗の回数は数え直しになる() throws Exception {
        mvc.perform(json(post("/api/auth/signup"), signupBody("alice", "password123", "アリス"))).andExpect(status().isCreated());
        for (int i = 0; i < LoginAttempts.MAX_FAILURES - 1; i++) {
            login("alice", "wrong");
        }
        assertThat(login("alice", "password123").getResponse().getStatus()).isEqualTo(200);
        for (int i = 0; i < LoginAttempts.MAX_FAILURES - 1; i++) {
            login("alice", "wrong");
        }
        assertThat(login("alice", "password123").getResponse().getStatus()).isEqualTo(200);
    }

    // ---- /me

    @Test
    void 未ログインの_meは401() throws Exception {
        MvcResult r = mvc.perform(get("/api/me")).andExpect(status().isUnauthorized()).andReturn();
        OpenApiContract.assertConforms(r, "get", "/me");
    }

    @Test
    void 自分の情報を取得できる() throws Exception {
        UUID alice = data.user("alice", "アリス");
        MvcResult r = mvc.perform(get("/api/me").with(as(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(alice.toString()))
                .andExpect(jsonPath("$.displayName").value("アリス"))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/me");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("password").doesNotContain("hash");
    }

    @Test
    void アカウントが無くなったセッションは401() throws Exception {
        mvc.perform(get("/api/me").with(as(UUID.randomUUID()))).andExpect(status().isUnauthorized());
    }

    // ---- プロフィールの更新

    @Test
    void 表示名を変えられる_前後の空白は除く() throws Exception {
        UUID alice = data.user("alice", "アリス");
        MvcResult r = mvc.perform(patch("/api/me").with(as(alice)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"  ありす  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("ありす"))
                .andExpect(jsonPath("$.avatarUrl").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "patch", "/me");

        // 何も送らなければ、何も変わらない
        mvc.perform(patch("/api/me").with(as(alice)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("ありす"));
    }

    @Test
    void プロフィールの入力が正しくないと400() throws Exception {
        UUID alice = data.user("alice", "アリス");
        for (String bad : new String[] {
                "{\"displayName\":\"\"}", "{\"displayName\":\"   \"}", "{\"displayName\":null}",
                "{\"displayName\":\"%s\"}".formatted("あ".repeat(21)),
                // アバターは、写真のアップロード（Phase 7 の手順 4）まで使えない
                "{\"avatarPhotoId\":\"%s\"}".formatted(UUID.randomUUID())}) {
            MvcResult r = mvc.perform(patch("/api/me").with(as(alice)).contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isBadRequest()).andReturn();
            OpenApiContract.assertConforms(r, "patch", "/me");
        }
        assertThat(jdbc.sql("SELECT display_name FROM users").query(String.class).single()).isEqualTo("アリス");
    }

    @Test
    void 表示名は20文字まで() throws Exception {
        UUID alice = data.user("alice", "アリス");
        mvc.perform(patch("/api/me").with(as(alice)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"%s\"}".formatted("あ".repeat(20))))
                .andExpect(status().isOk());
    }

    @Test
    void 未ログインやCSRFなしの更新は拒否される() throws Exception {
        UUID alice = data.user("alice", "アリス");
        mvc.perform(patch("/api/me").with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/me").with(asWithoutCsrf(alice)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void 他人のプロフィールは_変更できない_APIにユーザーIDを渡す口がない() throws Exception {
        UUID alice = data.user("alice", "アリス");
        UUID bob = data.user("bob", "ボブ");
        mvc.perform(patch("/api/me").with(as(alice)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"%s\",\"displayName\":\"改ざん\"}".formatted(bob)))
                .andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT display_name FROM users WHERE id = ?").param(bob).query(String.class).single()).isEqualTo("ボブ");
    }
}
