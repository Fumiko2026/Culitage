package com.culitage.photo;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** 写真のアップロード（FR-POST-06、docs/api-design.md の 4 章）と、アバター（FR-AUTH-03）。本物の S3（RustFS）を使う。 */
@IntegrationTest
class UploadApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired JdbcClient jdbc;
    @Autowired PhotoService photos;

    UUID demo;
    UUID kenta;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo", "デモ");
        kenta = data.user("kenta", "けんた");
    }

    MvcResult start(UUID user, String body) throws Exception {
        return mvc.perform(post("/api/uploads").with(as(user)).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    // ---- 開始

    @Test
    void 開始すると_署名付きPOSTを受け取る() throws Exception {
        Uploads.Started s = Uploads.start(mvc, demo, "post", "image/jpeg", 1000);
        OpenApiContract.assertConforms(s.result(), "post", "/uploads");
        assertThat(s.fields()).containsKeys("key", "policy", "x-amz-signature", "Content-Type");
        // キーにファイル名や表示名は入らない
        assertThat(s.fields().get("key")).isEqualTo("post/" + demo + "/" + s.photoId());
    }

    @Test
    void 種類とサイズと用途が正しくないと400() throws Exception {
        for (String bad : new String[] {
                "{\"purpose\":\"post\",\"contentType\":\"image/svg+xml\",\"sizeBytes\":100}",
                "{\"purpose\":\"post\",\"contentType\":\"image/gif\",\"sizeBytes\":100}",
                "{\"purpose\":\"post\",\"contentType\":\"image/jpeg\",\"sizeBytes\":10485761}",
                "{\"purpose\":\"post\",\"contentType\":\"image/jpeg\",\"sizeBytes\":0}",
                "{\"purpose\":\"video\",\"contentType\":\"image/jpeg\",\"sizeBytes\":100}"}) {
            MvcResult r = start(demo, bad);
            assertThat(r.getResponse().getStatus()).as(bad).isEqualTo(400);
            OpenApiContract.assertConforms(r, "post", "/uploads");
        }
        assertThat(data.count("photos")).isZero();
        mvc.perform(post("/api/uploads").with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"purpose\":\"post\",\"contentType\":\"image/jpeg\",\"sizeBytes\":100}"))
                .andExpect(status().isUnauthorized());
    }

    // ---- S3 が条件に合わないものを断る

    @Test
    void 申告と違うサイズや形式は_S3が断る() throws Exception {
        Uploads.Started s = Uploads.start(mvc, demo, "post", "image/jpeg", Uploads.JPEG.length);
        assertThat(Uploads.toS3(s, "image/jpeg", new byte[Uploads.JPEG.length + 1])).isBetween(400, 403); // サイズが違う
        // Content-Type（フォームの項目）を書き換えると、署名した条件と合わない
        s.fields().put("Content-Type", "image/png");
        assertThat(Uploads.toS3(s, "image/png", Uploads.JPEG)).isBetween(400, 403); // Amazon S3 は 403、RustFS は 400
    }

    // ---- 完了

    @Test
    void 完了で先頭バイトを確かめ_検証済みになる_見るURLが使える() throws Exception {
        Uploads.Started s = Uploads.start(mvc, demo, "post", "image/jpeg", Uploads.JPEG.length);
        assertThat(Uploads.toS3(s, "image/jpeg", Uploads.JPEG)).isBetween(200, 204);
        MvcResult r = mvc.perform(post("/api/uploads/{id}/complete", s.photoId()).with(as(demo)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(s.photoId().toString())).andReturn();
        OpenApiContract.assertConforms(r, "post", "/uploads/{photoId}/complete");
        assertThat(Uploads.fetch(JsonPath.read(r.getResponse().getContentAsString(), "$.url"))).isEqualTo(200);
        assertThat(jdbc.sql("SELECT verified_at IS NOT NULL FROM photos WHERE id = ?").param(s.photoId())
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void 中身が申告の形式と違うと_消して400() throws Exception {
        // PNG の中身を、JPEG と申告して送る（S3 は中身を見ないので通る）
        Uploads.Started s = Uploads.start(mvc, demo, "post", "image/jpeg", Uploads.PNG.length);
        assertThat(Uploads.toS3(s, "image/jpeg", Uploads.PNG)).isBetween(200, 204);
        MvcResult r = mvc.perform(post("/api/uploads/{id}/complete", s.photoId()).with(as(demo)))
                .andExpect(status().isBadRequest()).andReturn();
        OpenApiContract.assertConforms(r, "post", "/uploads/{photoId}/complete");
        assertThat(data.count("photos")).isZero();
    }

    @Test
    void S3に届いていなければ400_ほかの人の写真は404() throws Exception {
        Uploads.Started s = Uploads.start(mvc, demo, "post", "image/jpeg", Uploads.JPEG.length);
        mvc.perform(post("/api/uploads/{id}/complete", s.photoId()).with(as(kenta))).andExpect(status().isNotFound());
        mvc.perform(post("/api/uploads/{id}/complete", s.photoId()).with(as(demo))).andExpect(status().isBadRequest());
    }

    // ---- アバター

    String me(UUID user, String body) throws Exception {
        MvcResult r = mvc.perform(patch("/api/me").with(as(user)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn();
        OpenApiContract.assertConforms(r, "patch", "/me");
        return r.getResponse().getStatus() + " " + r.getResponse().getContentAsString();
    }

    @Test
    void アバターを設定し_差し替えると古い画像は消え_nullで外せる() throws Exception {
        UUID first = Uploads.verified(mvc, demo, "avatar");
        String set = me(demo, "{\"avatarPhotoId\":\"%s\"}".formatted(first));
        assertThat(set).startsWith("200");
        String url = JsonPath.read(set.substring(4), "$.avatarUrl");
        assertThat(Uploads.fetch(url)).isEqualTo(200);

        UUID second = Uploads.verified(mvc, demo, "avatar");
        assertThat(me(demo, "{\"avatarPhotoId\":\"%s\"}".formatted(second))).startsWith("200");
        assertThat(jdbc.sql("SELECT count(*) FROM photos WHERE id = ?").param(first).query(Integer.class).single()).isZero();

        String removed = me(demo, "{\"avatarPhotoId\":null}");
        assertThat(JsonPath.<Object>read(removed.substring(4), "$.avatarUrl")).isNull();
        assertThat(data.count("photos")).isZero();
    }

    @Test
    void ほかの人の画像や料理の写真や未検証の画像はアバターにできない() throws Exception {
        UUID kentas = Uploads.verified(mvc, kenta, "avatar");
        UUID dish = Uploads.verified(mvc, demo, "post");
        UUID unverified = Uploads.start(mvc, demo, "avatar", "image/jpeg", 100).photoId();
        for (UUID bad : new UUID[] {kentas, dish, unverified, UUID.randomUUID()}) {
            assertThat(me(demo, "{\"avatarPhotoId\":\"%s\"}".formatted(bad))).startsWith("400");
        }
    }

    @Test
    void 団員の一覧にアバターのURLが出る() throws Exception {
        UUID avatar = Uploads.verified(mvc, kenta, "avatar");
        me(kenta, "{\"avatarPhotoId\":\"%s\"}".formatted(avatar));
        UUID brigade = data.brigade(demo);
        data.member(brigade, kenta);
        MvcResult r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/brigades/{id}/members", brigade).with(as(demo)))
                .andExpect(jsonPath("$[1].user.avatarUrl").isString())
                .andExpect(jsonPath("$[0].user.avatarUrl").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/members");
    }

    // ---- 掃除

    @Test
    void 使われないまま24時間たった写真は消える_アバターと投稿の写真は残る() throws Exception {
        UUID orphan = Uploads.verified(mvc, demo, "post");
        UUID avatar = Uploads.verified(mvc, demo, "avatar");
        me(demo, "{\"avatarPhotoId\":\"%s\"}".formatted(avatar));
        UUID brigade = data.brigade(demo);
        UUID post = data.post(brigade, demo, TestData.KYOTO, "湯豆腐");
        UUID attached = data.photo(post, demo, 1);
        UUID fresh = Uploads.verified(mvc, demo, "post"); // まだ 24 時間たっていない
        jdbc.sql("UPDATE photos SET created_at = ? WHERE id <> ?").params(OffsetDateTime.now().minusHours(25), fresh).update();

        photos.cleanOrphans();
        assertThat(jdbc.sql("SELECT id FROM photos").query(UUID.class).list()).containsExactlyInAnyOrder(avatar, attached, fresh);
        assertThat(orphan).isNotNull();
    }
}
