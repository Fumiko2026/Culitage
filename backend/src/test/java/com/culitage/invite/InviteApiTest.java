package com.culitage.invite;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.support.IntegrationTest;
import com.culitage.support.OpenApiContract;
import com.culitage.support.TestData;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** 招待リンク（FR-TEAM-02、03）。発行、一覧、無効化の権限と、参加の流れを確かめる。 */
@IntegrationTest
class InviteApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired JdbcClient jdbc;

    UUID demo;
    UUID kenta;
    UUID yuto;
    UUID aoi;
    UUID brigade;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo", "デモ");
        kenta = data.user("kenta", "けんた");
        yuto = data.user("yuto", "ゆうと");
        aoi = data.user("aoi", "あおい"); // まだ団員でない
        brigade = data.brigade(demo, "ごはん旅団");
        data.member(brigade, kenta);
        data.member(brigade, yuto);
    }

    UUID issue(UUID by) throws Exception {
        MvcResult r = mvc.perform(post("/api/brigades/{id}/invites", brigade).with(as(by)))
                .andExpect(status().isCreated()).andReturn();
        OpenApiContract.assertConforms(r, "post", "/brigades/{brigadeId}/invites");
        return UUID.fromString(com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.id"));
    }

    // ---- 発行・一覧・無効化

    @Test
    void 団員は発行でき_7日間有効() throws Exception {
        UUID invite = issue(kenta);
        assertThat(jdbc.sql("SELECT expires_at - created_at = interval '7 days' FROM invites WHERE id = ?")
                .param(invite).query(Boolean.class).single()).isTrue();
        mvc.perform(post("/api/brigades/{id}/invites", brigade).with(as(aoi))).andExpect(status().isNotFound());
        mvc.perform(post("/api/brigades/{id}/invites", brigade).with(anonymousWithCsrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void 一覧は有効なものだけ_無効にできるかが付く() throws Exception {
        UUID byKenta = issue(kenta);
        UUID byYuto = issue(yuto);
        UUID revoked = issue(yuto);
        jdbc.sql("UPDATE invites SET revoked_at = now() WHERE id = ?").param(revoked).update();
        UUID expired = issue(yuto);
        jdbc.sql("UPDATE invites SET created_at = now() - interval '8 days', expires_at = now() - interval '1 day' WHERE id = ?")
                .param(expired).update();

        MvcResult r = mvc.perform(get("/api/brigades/{id}/invites", brigade).with(as(kenta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == '%s')].canRevoke".formatted(byKenta)).value(true))
                .andExpect(jsonPath("$[?(@.id == '%s')].canRevoke".formatted(byYuto)).value(false))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/invites");
        // 団長は全部を無効にできる
        mvc.perform(get("/api/brigades/{id}/invites", brigade).with(as(demo)))
                .andExpect(jsonPath("$[?(@.canRevoke == false)]").isEmpty());
        mvc.perform(get("/api/brigades/{id}/invites", brigade).with(as(aoi))).andExpect(status().isNotFound());
    }

    @Test
    void 無効にできるのは発行した本人と団長だけ() throws Exception {
        UUID byYuto = issue(yuto);
        String url = "/api/brigades/{id}/invites/{inviteId}/revoke";
        MvcResult forbidden = mvc.perform(post(url, brigade, byYuto).with(as(kenta)))
                .andExpect(status().isForbidden()).andReturn();
        OpenApiContract.assertConforms(forbidden, "post", "/brigades/{brigadeId}/invites/{inviteId}/revoke");
        mvc.perform(post(url, brigade, byYuto).with(as(aoi))).andExpect(status().isNotFound());

        MvcResult own = mvc.perform(post(url, brigade, byYuto).with(as(yuto))).andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(own, "post", "/brigades/{brigadeId}/invites/{inviteId}/revoke");
        mvc.perform(post(url, brigade, byYuto).with(as(yuto))).andExpect(status().isNoContent()); // 2 回目も 204

        UUID byKenta = issue(kenta);
        mvc.perform(post(url, brigade, byKenta).with(as(demo))).andExpect(status().isNoContent()); // 団長
    }

    @Test
    void ほかの旅団のリンクは無効にできない() throws Exception {
        UUID otherBrigade = data.brigade(aoi, "ほかの旅団");
        UUID otherInvite = data.invite(otherBrigade, aoi);
        // 自分の旅団の URL に、ほかの旅団のリンクの ID を入れても 404
        mvc.perform(post("/api/brigades/{id}/invites/{inviteId}/revoke", brigade, otherInvite).with(as(demo)))
                .andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT revoked_at IS NULL FROM invites WHERE id = ?").param(otherInvite)
                .query(Boolean.class).single()).isTrue();
    }

    // ---- 開く・参加する

    @Test
    void リンクを開くと_旅団名と団員数だけが分かる() throws Exception {
        UUID invite = issue(kenta);
        MvcResult r = mvc.perform(get("/api/invites/{id}", invite).with(as(aoi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("active"))
                .andExpect(jsonPath("$.brigade.name").value("ごはん旅団"))
                .andExpect(jsonPath("$.brigade.memberCount").value(3))
                .andExpect(jsonPath("$.alreadyMember").value(false))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/invites/{inviteId}");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("けんた").doesNotContain("デモ");

        mvc.perform(get("/api/invites/{id}", invite)).andExpect(status().isUnauthorized()); // ログインしてから
        mvc.perform(get("/api/invites/{id}", UUID.randomUUID()).with(as(aoi))).andExpect(status().isNotFound());
    }

    @Test
    void 参加すると団員になる_2回目は409() throws Exception {
        UUID invite = issue(kenta);
        MvcResult r = mvc.perform(post("/api/invites/{id}/accept", invite).with(as(aoi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(brigade.toString()))
                .andExpect(jsonPath("$.myRole").value("member"))
                .andExpect(jsonPath("$.memberCount").value(4))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/invites/{inviteId}/accept");
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(aoi))).andExpect(status().isOk());

        MvcResult again = mvc.perform(post("/api/invites/{id}/accept", invite).with(as(aoi)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_MEMBER")).andReturn();
        OpenApiContract.assertConforms(again, "post", "/invites/{inviteId}/accept");
        mvc.perform(get("/api/invites/{id}", invite).with(as(aoi))).andExpect(jsonPath("$.alreadyMember").value(true));
    }

    @Test
    void 期限切れと無効にしたリンクでは参加できない_410() throws Exception {
        UUID expired = issue(kenta);
        jdbc.sql("UPDATE invites SET created_at = now() - interval '8 days', expires_at = now() - interval '1 day' WHERE id = ?")
                .param(expired).update();
        MvcResult r = mvc.perform(post("/api/invites/{id}/accept", expired).with(as(aoi)))
                .andExpect(status().isGone()).andExpect(jsonPath("$.code").value("INVITE_EXPIRED")).andReturn();
        OpenApiContract.assertConforms(r, "post", "/invites/{inviteId}/accept");
        mvc.perform(get("/api/invites/{id}", expired).with(as(aoi))).andExpect(jsonPath("$.status").value("expired"));

        UUID revoked = issue(kenta);
        mvc.perform(post("/api/brigades/{id}/invites/{inviteId}/revoke", brigade, revoked).with(as(kenta)));
        mvc.perform(post("/api/invites/{id}/accept", revoked).with(as(aoi)))
                .andExpect(status().isGone()).andExpect(jsonPath("$.code").value("INVITE_REVOKED"));
        mvc.perform(get("/api/invites/{id}", revoked).with(as(aoi))).andExpect(jsonPath("$.status").value("revoked"));
        assertThat(jdbc.sql("SELECT count(*) FROM brigade_members WHERE user_id = ?").param(aoi).query(Integer.class)
                .single()).isZero();
    }

    @Test
    void 発行した人が抜けると_そのリンクは使えなくなる() throws Exception {
        UUID invite = issue(yuto);
        mvc.perform(post("/api/brigades/{id}/leave", brigade).with(as(yuto))).andExpect(status().isNoContent());
        mvc.perform(get("/api/invites/{id}", invite).with(as(aoi))).andExpect(status().isNotFound());
        mvc.perform(post("/api/invites/{id}/accept", invite).with(as(aoi))).andExpect(status().isNotFound());
    }
}
