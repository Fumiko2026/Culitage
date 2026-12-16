package com.culitage.post;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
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
import com.culitage.support.Uploads;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * ごはん投稿（FR-POST-01〜05、FR-TEAM-07、FR-SITE-04）。団長（demo）、団員（kenta、yuto）、旅団の外の人（outsider）で、
 * 許される場合と拒否される場合を確かめる。写真は本物の S3（RustFS）にアップロードする。
 */
@IntegrationTest
class PostApiTest {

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
        brigade = data.brigade(demo);
        data.member(brigade, kenta);
        data.member(brigade, yuto);
    }

    static String ids(UUID... photos) {
        return String.join(",", Arrays.stream(photos).map(id -> "\"" + id + "\"").toList());
    }

    MvcResult create(UUID user, String body) throws Exception {
        MvcResult r = mvc.perform(post("/api/brigades/{id}/posts", brigade).with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        OpenApiContract.assertConforms(r, "post", "/brigades/{brigadeId}/posts");
        return r;
    }

    /** 写真を 1 枚アップロードして、投稿する */
    UUID postWithPhoto(UUID user, int siteId, String dish) throws Exception {
        UUID photo = Uploads.verified(mvc, user, "post");
        MvcResult r = create(user, "{\"siteId\":%d,\"dishName\":\"%s\",\"photoIds\":[%s]}".formatted(siteId, dish, ids(photo)));
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return UUID.fromString(JsonPath.read(r.getResponse().getContentAsString(), "$.id"));
    }

    // ---- 作成

    @Test
    void 団員は写真つきで投稿でき_写真は並べた順() throws Exception {
        UUID p1 = Uploads.verified(mvc, kenta, "post");
        UUID p2 = Uploads.verified(mvc, kenta, "post");
        MvcResult r = create(kenta, """
                {"siteId":%d,"dishName":"  エッグタルト  ","memo":"サクサク","recipe":"1. 生地を焼く",
                 "referenceUrl":"https://example.com/recipe","photoIds":[%s]}""".formatted(MACAO, ids(p2, p1)));
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        String json = r.getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(json, "$.dishName")).isEqualTo("エッグタルト");
        assertThat(JsonPath.<String>read(json, "$.site.nameJa")).isEqualTo("マカオ歴史地区");
        assertThat(JsonPath.<String>read(json, "$.author.displayName")).isEqualTo("けんた");
        assertThat(JsonPath.<List<String>>read(json, "$.photos[*].id")).containsExactly(p2.toString(), p1.toString());
        assertThat(JsonPath.<Boolean>read(json, "$.canEdit")).isTrue();
        assertThat(JsonPath.<Boolean>read(json, "$.topicCleared")).isFalse();
        assertThat(Uploads.fetch(JsonPath.read(json, "$.photos[0].url"))).isEqualTo(200);
    }

    @Test
    void 入力が正しくないと400() throws Exception {
        UUID photo = Uploads.verified(mvc, kenta, "post");
        String ok = ids(photo);
        for (String bad : new String[] {
                "{\"siteId\":%d,\"dishName\":\"\",\"photoIds\":[%s]}".formatted(MACAO, ok),
                "{\"siteId\":%d,\"dishName\":\"%s\",\"photoIds\":[%s]}".formatted(MACAO, "あ".repeat(61), ok),
                "{\"siteId\":%d,\"dishName\":\"x\",\"memo\":\"%s\",\"photoIds\":[%s]}".formatted(MACAO, "あ".repeat(301), ok),
                "{\"siteId\":%d,\"dishName\":\"x\",\"recipe\":\"%s\",\"photoIds\":[%s]}".formatted(MACAO, "あ".repeat(3001), ok),
                "{\"siteId\":%d,\"dishName\":\"x\",\"referenceUrl\":\"javascript:alert(1)\",\"photoIds\":[%s]}".formatted(MACAO, ok),
                "{\"siteId\":999999,\"dishName\":\"x\",\"photoIds\":[%s]}".formatted(ok),
                "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[]}".formatted(MACAO),
                "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s,%s]}".formatted(MACAO, ok, ok)}) {
            assertThat(create(kenta, bad).getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        assertThat(data.count("posts")).isZero();
    }

    @Test
    void 写真は5枚以上だめ_ほかの人の写真や未検証や使用済みの写真もだめ() throws Exception {
        UUID[] five = new UUID[5];
        for (int i = 0; i < 5; i++) {
            five[i] = Uploads.verified(mvc, kenta, "post");
        }
        assertThat(create(kenta, "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s]}".formatted(MACAO, ids(five)))
                .getResponse().getStatus()).isEqualTo(400);

        UUID yutos = Uploads.verified(mvc, yuto, "post");
        UUID unverified = Uploads.start(mvc, kenta, "post", "image/jpeg", 100).photoId();
        UUID avatar = Uploads.verified(mvc, kenta, "avatar");
        UUID used = Uploads.verified(mvc, kenta, "post");
        assertThat(create(kenta, "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s]}".formatted(MACAO, ids(used)))
                .getResponse().getStatus()).isEqualTo(201);
        for (UUID bad : new UUID[] {yutos, unverified, avatar, used}) {
            assertThat(create(kenta, "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s]}".formatted(MACAO, ids(bad)))
                    .getResponse().getStatus()).isEqualTo(400);
        }
    }

    @Test
    void 旅団の外の人は投稿できず_未ログインは401() throws Exception {
        UUID photo = Uploads.verified(mvc, outsider, "post");
        assertThat(create(outsider, "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s]}".formatted(MACAO, ids(photo)))
                .getResponse().getStatus()).isEqualTo(404);
        mvc.perform(post("/api/brigades/{id}/posts", brigade).with(anonymousWithCsrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
    }

    @Test
    void お題の遺産に最初に投稿すると_お題クリアになる() throws Exception {
        data.topic(brigade, MACAO, demo, OffsetDateTime.now().minusMinutes(1));
        UUID first = Uploads.verified(mvc, kenta, "post");
        MvcResult r = create(kenta, "{\"siteId\":%d,\"dishName\":\"エッグタルト\",\"photoIds\":[%s]}".formatted(MACAO, ids(first)));
        assertThat(JsonPath.<Boolean>read(r.getResponse().getContentAsString(), "$.topicCleared")).isTrue();
        UUID second = Uploads.verified(mvc, yuto, "post");
        MvcResult r2 = create(yuto, "{\"siteId\":%d,\"dishName\":\"ミンチー\",\"photoIds\":[%s]}".formatted(MACAO, ids(second)));
        assertThat(JsonPath.<Boolean>read(r2.getResponse().getContentAsString(), "$.topicCleared")).isFalse();
    }

    // ---- 一覧（タイムライン、遺産ごと）

    @Test
    void 一覧は新しい順で_続きをbeforeで読める_遺産で絞り込める() throws Exception {
        UUID a = data.post(brigade, kenta, KYOTO, "湯豆腐");
        UUID b = data.post(brigade, yuto, MACAO, "エッグタルト");
        UUID c = data.post(brigade, kenta, MACAO, "ミンチー");
        data.photo(a, kenta, 1); // 投稿には写真が 1 枚以上ある（API が守る）
        data.photo(b, yuto, 1);
        data.photo(c, kenta, 1);

        MvcResult page1 = mvc.perform(get("/api/brigades/{id}/posts", brigade).param("limit", "2").with(as(demo)))
                .andExpect(status().isOk()).andReturn();
        OpenApiContract.assertConforms(page1, "get", "/brigades/{brigadeId}/posts");
        String json = page1.getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(json, "$.items[*].id")).containsExactly(c.toString(), b.toString());
        assertThat(JsonPath.<String>read(json, "$.nextBefore")).isEqualTo(b.toString());

        MvcResult page2 = mvc.perform(get("/api/brigades/{id}/posts", brigade).param("limit", "2")
                        .param("before", b.toString()).with(as(demo))).andReturn();
        String json2 = page2.getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(json2, "$.items[*].id")).containsExactly(a.toString());
        assertThat(JsonPath.<Object>read(json2, "$.nextBefore")).isNull();
        assertThat(JsonPath.<List<String>>read(json2, "$.items[0].photos[*].id")).hasSize(1);

        MvcResult macao = mvc.perform(get("/api/brigades/{id}/posts", brigade).param("siteId", String.valueOf(MACAO))
                .with(as(demo))).andReturn();
        assertThat(JsonPath.<List<String>>read(macao.getResponse().getContentAsString(), "$.items[*].id"))
                .containsExactly(c.toString(), b.toString());
    }

    @Test
    void 編集と削除ができるかが_人ごとに付く() throws Exception {
        data.post(brigade, kenta, KYOTO, "湯豆腐");
        mvc.perform(get("/api/brigades/{id}/posts", brigade).with(as(kenta)))
                .andExpect(jsonPath("$.items[0].canEdit").value(true)).andExpect(jsonPath("$.items[0].canDelete").value(true));
        mvc.perform(get("/api/brigades/{id}/posts", brigade).with(as(yuto)))
                .andExpect(jsonPath("$.items[0].canEdit").value(false)).andExpect(jsonPath("$.items[0].canDelete").value(false));
        // 団長は消せるが、編集はできない
        mvc.perform(get("/api/brigades/{id}/posts", brigade).with(as(demo)))
                .andExpect(jsonPath("$.items[0].canEdit").value(false)).andExpect(jsonPath("$.items[0].canDelete").value(true));
    }

    @Test
    void 旅団の外の人は一覧も1件も見られない_404() throws Exception {
        UUID p = data.post(brigade, kenta, KYOTO, "湯豆腐");
        data.photo(p, kenta, 1);
        mvc.perform(get("/api/brigades/{id}/posts", brigade).with(as(outsider))).andExpect(status().isNotFound());
        MvcResult r = mvc.perform(get("/api/posts/{id}", p).with(as(outsider))).andExpect(status().isNotFound()).andReturn();
        OpenApiContract.assertConforms(r, "get", "/posts/{postId}");
        MvcResult ok = mvc.perform(get("/api/posts/{id}", p).with(as(yuto))).andExpect(status().isOk()).andReturn();
        OpenApiContract.assertConforms(ok, "get", "/posts/{postId}");
    }

    // ---- 編集

    @Test
    void 本人は編集でき_写真の差し替えで外した写真は消える() throws Exception {
        UUID post = postWithPhoto(kenta, MACAO, "エッグタルト");
        UUID old = jdbc.sql("SELECT id FROM photos WHERE post_id = ?").param(post).query(UUID.class).single();
        UUID added = Uploads.verified(mvc, kenta, "post");
        MvcResult r = mvc.perform(patch("/api/posts/{id}", post).with(as(kenta)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dishName\":\"ポルトガル風エッグタルト\",\"referenceUrl\":null,\"photoIds\":[%s]}".formatted(ids(added))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dishName").value("ポルトガル風エッグタルト"))
                .andExpect(jsonPath("$.photos.length()").value(1))
                .andExpect(jsonPath("$.photos[0].id").value(added.toString()))
                .andReturn();
        OpenApiContract.assertConforms(r, "patch", "/posts/{postId}");
        assertThat(jdbc.sql("SELECT count(*) FROM photos WHERE id = ?").param(old).query(Integer.class).single()).isZero();
    }

    @Test
    void 写真の順番を入れ替えられる() throws Exception {
        UUID p1 = Uploads.verified(mvc, kenta, "post");
        UUID p2 = Uploads.verified(mvc, kenta, "post");
        String id = JsonPath.read(create(kenta, "{\"siteId\":%d,\"dishName\":\"x\",\"photoIds\":[%s]}"
                .formatted(MACAO, ids(p1, p2))).getResponse().getContentAsString(), "$.id");
        mvc.perform(patch("/api/posts/{id}", id).with(as(kenta)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"photoIds\":[%s]}".formatted(ids(p2, p1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].id").value(p2.toString()))
                .andExpect(jsonPath("$.photos[1].id").value(p1.toString()));
    }

    @Test
    void ほかの人は団長でも編集できず_遺産も変えられない() throws Exception {
        UUID post = data.post(brigade, kenta, MACAO, "エッグタルト");
        String body = "{\"dishName\":\"のっとり\"}";
        MvcResult r = mvc.perform(patch("/api/posts/{id}", post).with(as(demo)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden()).andReturn();
        OpenApiContract.assertConforms(r, "patch", "/posts/{postId}");
        mvc.perform(patch("/api/posts/{id}", post).with(as(yuto)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/posts/{id}", post).with(as(outsider)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/posts/{id}", post).with(as(kenta)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"siteId\":%d}".formatted(KYOTO))).andExpect(status().isBadRequest());
        assertThat(jdbc.sql("SELECT dish_name FROM posts").query(String.class).single()).isEqualTo("エッグタルト");
    }

    // ---- 削除

    @Test
    void 本人と団長は削除でき_ほかの団員はできない() throws Exception {
        UUID byKenta = postWithPhoto(kenta, MACAO, "エッグタルト");
        UUID byYuto = data.post(brigade, yuto, KYOTO, "湯豆腐");
        MvcResult forbidden = mvc.perform(delete("/api/posts/{id}", byKenta).with(as(yuto)))
                .andExpect(status().isForbidden()).andReturn();
        OpenApiContract.assertConforms(forbidden, "delete", "/posts/{postId}");
        mvc.perform(delete("/api/posts/{id}", byKenta).with(as(outsider))).andExpect(status().isNotFound());

        MvcResult own = mvc.perform(delete("/api/posts/{id}", byKenta).with(as(kenta)))
                .andExpect(status().isNoContent()).andReturn();
        OpenApiContract.assertConforms(own, "delete", "/posts/{postId}");
        assertThat(data.count("photos")).isZero();
        mvc.perform(delete("/api/posts/{id}", byYuto).with(as(demo))).andExpect(status().isNoContent()); // 団長
        assertThat(data.count("posts")).isZero();
    }

    @Test
    void 投稿がなくなった遺産のスタンプは消える() throws Exception {
        UUID post = postWithPhoto(kenta, MACAO, "エッグタルト");
        mvc.perform(get("/api/brigades").with(as(kenta))).andExpect(jsonPath("$[0].stampCount").value(1));
        mvc.perform(delete("/api/posts/{id}", post).with(as(kenta))).andExpect(status().isNoContent());
        mvc.perform(get("/api/brigades").with(as(kenta))).andExpect(jsonPath("$[0].stampCount").value(0));
    }

    @Test
    void キックされた人の投稿の写真のファイルも消える() throws Exception {
        UUID post = postWithPhoto(yuto, MACAO, "エッグタルト");
        String url = JsonPath.read(mvc.perform(get("/api/posts/{id}", post).with(as(demo))).andReturn().getResponse()
                .getContentAsString(), "$.photos[0].url");
        assertThat(Uploads.fetch(url)).isEqualTo(200);
        mvc.perform(delete("/api/brigades/{id}/members/{userId}", brigade, yuto).with(as(demo)))
                .andExpect(status().isNoContent());
        assertThat(Uploads.fetch(url)).isEqualTo(404); // S3 のファイルも消えた
    }
}
