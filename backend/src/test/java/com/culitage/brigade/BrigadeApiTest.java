package com.culitage.brigade;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static com.culitage.support.TestData.ANGKOR;
import static com.culitage.support.TestData.KYOTO;
import static com.culitage.support.TestData.MACAO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.support.IntegrationTest;
import com.culitage.support.OpenApiContract;
import com.culitage.support.TestData;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 旅団と団員の API（FR-TEAM-01、04、05、要件定義書 3 章の権限表）。
 * 団長（demo）、団員（kenta、yuto）、旅団の外の人（outsider）で、許される場合と拒否される場合を確かめる。
 */
@IntegrationTest
class BrigadeApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired JdbcClient jdbc;

    UUID demo;
    UUID kenta;
    UUID yuto;
    UUID outsider;
    UUID brigade;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo", "デモ");
        kenta = data.user("kenta", "けんた");
        yuto = data.user("yuto", "ゆうと");
        outsider = data.user("outsider", "そと");
        brigade = data.brigade(demo, "ごはん旅団");
        data.member(brigade, kenta);
        data.member(brigade, yuto);
    }

    static String name(String name) {
        return "{\"name\":\"%s\"}".formatted(name);
    }

    // ---- 一覧・作成

    @Test
    void 自分の旅団だけが一覧に出る_スタンプ数とお題つき() throws Exception {
        UUID other = data.brigade(outsider, "ほかの旅団");
        data.post(brigade, kenta, KYOTO, "湯豆腐");
        data.post(brigade, yuto, KYOTO, "抹茶パフェ"); // 同じ遺産はスタンプ 1 つ
        data.post(brigade, yuto, ANGKOR, "アモック");
        data.topic(brigade, MACAO, kenta, OffsetDateTime.now());

        MvcResult r = mvc.perform(get("/api/brigades").with(as(kenta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("ごはん旅団"))
                .andExpect(jsonPath("$[0].myRole").value("member"))
                .andExpect(jsonPath("$[0].memberCount").value(3))
                .andExpect(jsonPath("$[0].stampCount").value(2))
                .andExpect(jsonPath("$[0].topicSite.id").value(MACAO))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades");
        assertThat(r.getResponse().getContentAsString()).doesNotContain(other.toString());
    }

    @Test
    void 旅団を作ると_作った人が団長になる() throws Exception {
        MvcResult r = mvc.perform(post("/api/brigades").with(as(outsider)).contentType(MediaType.APPLICATION_JSON)
                        .content(name("  そとの旅団  ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("そとの旅団"))
                .andExpect(jsonPath("$.myRole").value("leader"))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andExpect(jsonPath("$.topic").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "post", "/brigades");
    }

    @Test
    void 旅団名は1から30文字() throws Exception {
        for (String bad : new String[] {"", "   ", "あ".repeat(31)}) {
            MvcResult r = mvc.perform(post("/api/brigades").with(as(demo)).contentType(MediaType.APPLICATION_JSON)
                            .content(name(bad)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andReturn();
            OpenApiContract.assertConforms(r, "post", "/brigades");
        }
        mvc.perform(post("/api/brigades").with(as(demo)).contentType(MediaType.APPLICATION_JSON).content(name("あ".repeat(30))))
                .andExpect(status().isCreated());
    }

    @Test
    void 未ログインは401() throws Exception {
        mvc.perform(get("/api/brigades")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/brigades").with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content(name("x"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/brigades/{id}", brigade)).andExpect(status().isUnauthorized());
    }

    // ---- 旅団を見る

    @Test
    void 団員は旅団を見られる_お題と決めた人つき() throws Exception {
        data.topic(brigade, MACAO, kenta, OffsetDateTime.parse("2026-12-10T00:00:00Z"));
        MvcResult r = mvc.perform(get("/api/brigades/{id}", brigade).with(as(yuto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("member"))
                .andExpect(jsonPath("$.memberCount").value(3))
                .andExpect(jsonPath("$.topic.site.nameJa").value("マカオ歴史地区"))
                .andExpect(jsonPath("$.topic.setBy.displayName").value("けんた"))
                .andExpect(jsonPath("$.topic.clearedBy").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}");
    }

    @Test
    void お題を決めた後の最初の投稿がお題クリアになる() throws Exception {
        OffsetDateTime setAt = OffsetDateTime.parse("2026-12-10T00:00:00Z");
        data.topic(brigade, MACAO, kenta, setAt);
        data.post(brigade, demo, MACAO, "エッグタルト", setAt.minusDays(1)); // 決める前の投稿はクリアにしない
        data.post(brigade, yuto, MACAO, "ポルトガル風チキン", setAt.plusDays(1));
        data.post(brigade, kenta, MACAO, "マカオ風カレー", setAt.plusDays(2));
        MvcResult r = mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo)))
                .andExpect(jsonPath("$.topic.clearedBy.dishName").value("ポルトガル風チキン"))
                .andExpect(jsonPath("$.topic.clearedBy.author.displayName").value("ゆうと"))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}");
    }

    @Test
    void 旅団の外の人とない旅団は404_存在を教えない() throws Exception {
        MvcResult r = mvc.perform(get("/api/brigades/{id}", brigade).with(as(outsider)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND")).andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}");
        MvcResult none = mvc.perform(get("/api/brigades/{id}", UUID.randomUUID()).with(as(outsider)))
                .andExpect(status().isNotFound()).andReturn();
        // 「ある旅団」と「ない旅団」で、応答が同じ
        assertThat(none.getResponse().getContentAsString()).isEqualTo(r.getResponse().getContentAsString());
        mvc.perform(get("/api/brigades/{id}/members", brigade).with(as(outsider))).andExpect(status().isNotFound());
    }

    // ---- 旅団名の変更・旅団の削除（団長だけ）

    @Test
    void 旅団名は団長だけが変えられる() throws Exception {
        MvcResult forbidden = mvc.perform(patch("/api/brigades/{id}", brigade).with(as(kenta))
                        .contentType(MediaType.APPLICATION_JSON).content(name("のっとり旅団")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN")).andReturn();
        OpenApiContract.assertConforms(forbidden, "patch", "/brigades/{brigadeId}");
        mvc.perform(patch("/api/brigades/{id}", brigade).with(as(outsider)).contentType(MediaType.APPLICATION_JSON)
                .content(name("のっとり旅団"))).andExpect(status().isNotFound());

        MvcResult ok = mvc.perform(patch("/api/brigades/{id}", brigade).with(as(demo))
                        .contentType(MediaType.APPLICATION_JSON).content(name("世界ごはん旅団")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("世界ごはん旅団")).andReturn();
        OpenApiContract.assertConforms(ok, "patch", "/brigades/{brigadeId}");
    }

    @Test
    void 旅団は団長だけが削除できる_団員と投稿も消える() throws Exception {
        data.post(brigade, kenta, KYOTO, "湯豆腐");
        mvc.perform(delete("/api/brigades/{id}", brigade).with(as(kenta))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/brigades/{id}", brigade).with(as(outsider))).andExpect(status().isNotFound());

        MvcResult r = mvc.perform(delete("/api/brigades/{id}", brigade).with(as(demo)))
                .andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(r, "delete", "/brigades/{brigadeId}");
        assertThat(data.count("brigades")).isZero();
        assertThat(data.count("posts")).isZero();
        assertThat(data.count("users")).isEqualTo(4);
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo))).andExpect(status().isNotFound());
    }

    // ---- 団員の一覧・キック・抜ける

    @Test
    void 団員の一覧は団長が先() throws Exception {
        MvcResult r = mvc.perform(get("/api/brigades/{id}/members", brigade).with(as(yuto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].user.displayName").value("デモ"))
                .andExpect(jsonPath("$[0].role").value("leader"))
                .andExpect(jsonPath("$[1].role").value("member"))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/members");
        assertThat(r.getResponse().getContentAsString()).doesNotContain("kenta"); // ユーザー ID（ログインに使う）は出さない
    }

    @Test
    void キックは団長だけ_キックされた人の投稿と招待リンクが消える() throws Exception {
        data.post(brigade, yuto, ANGKOR, "アモック");
        data.post(brigade, kenta, KYOTO, "湯豆腐");
        data.invite(brigade, yuto);
        String url = "/api/brigades/{id}/members/{userId}";

        MvcResult forbidden = mvc.perform(delete(url, brigade, yuto).with(as(kenta)))
                .andExpect(status().isForbidden()).andReturn();
        OpenApiContract.assertConforms(forbidden, "delete", "/brigades/{brigadeId}/members/{userId}");
        mvc.perform(delete(url, brigade, yuto).with(as(outsider))).andExpect(status().isNotFound());
        mvc.perform(delete(url, brigade, yuto).with(anonymousWithCsrf())).andExpect(status().isUnauthorized());

        MvcResult ok = mvc.perform(delete(url, brigade, yuto).with(as(demo))).andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(ok, "delete", "/brigades/{brigadeId}/members/{userId}");
        assertThat(jdbc.sql("SELECT count(*) FROM posts WHERE author_id = ?").param(yuto).query(Integer.class).single())
                .isZero();
        assertThat(data.count("posts")).isEqualTo(1); // kenta の投稿は残る
        assertThat(data.count("invites")).isZero();
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(yuto))).andExpect(status().isNotFound());
        mvc.perform(get("/api/brigades").with(as(demo))).andExpect(jsonPath("$[0].stampCount").value(1));
    }

    @Test
    void 団長は自分をキックできず_団員でない人は404() throws Exception {
        MvcResult self = mvc.perform(delete("/api/brigades/{id}/members/{userId}", brigade, demo).with(as(demo)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT")).andReturn();
        OpenApiContract.assertConforms(self, "delete", "/brigades/{brigadeId}/members/{userId}");
        mvc.perform(delete("/api/brigades/{id}/members/{userId}", brigade, outsider).with(as(demo)))
                .andExpect(status().isNotFound());
    }

    @Test
    void 団員は抜けられる_団長は抜けられない() throws Exception {
        data.post(brigade, kenta, KYOTO, "湯豆腐");
        MvcResult ok = mvc.perform(post("/api/brigades/{id}/leave", brigade).with(as(kenta)))
                .andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(ok, "post", "/brigades/{brigadeId}/leave");
        assertThat(data.count("posts")).isZero();
        mvc.perform(get("/api/brigades").with(as(kenta))).andExpect(jsonPath("$.length()").value(0));

        MvcResult leader = mvc.perform(post("/api/brigades/{id}/leave", brigade).with(as(demo)))
                .andExpect(status().isConflict()).andReturn();
        OpenApiContract.assertConforms(leader, "post", "/brigades/{brigadeId}/leave");
        mvc.perform(post("/api/brigades/{id}/leave", brigade).with(as(outsider))).andExpect(status().isNotFound());
    }

    @Test
    void お題を決めた人が抜けると_お題は残り名前は出ない() throws Exception {
        data.topic(brigade, MACAO, kenta, OffsetDateTime.now());
        mvc.perform(post("/api/brigades/{id}/leave", brigade).with(as(kenta))).andExpect(status().isNoContent());
        MvcResult r = mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo)))
                .andExpect(jsonPath("$.topic.site.id").value(MACAO))
                .andExpect(jsonPath("$.topic.setBy").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}");
    }
}
