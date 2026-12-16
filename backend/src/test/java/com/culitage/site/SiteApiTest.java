package com.culitage.site;

import static com.culitage.support.TestAuth.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.support.IntegrationTest;
import com.culitage.support.OpenApiContract;
import com.culitage.support.TestData;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** 世界遺産の API（FR-SITE-01〜03）。 */
@IntegrationTest
class SiteApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    UUID demo;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo");
    }

    @Test
    void 全世界遺産と国を返す_OpenAPIに合う() throws Exception {
        MvcResult r = mvc.perform(get("/api/sites").with(as(demo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sites.length()").value(1273))
                .andExpect(jsonPath("$.countries.length()").value(175))
                .andExpect(jsonPath("$.attribution").value(org.hamcrest.Matchers.containsString("Wikidata")))
                // 古都京都（688）。国は日本
                .andExpect(jsonPath("$.sites[?(@.id == 688)].nameJa").value("古都京都の文化財"))
                .andExpect(jsonPath("$.sites[?(@.id == 688)].countryCodes[0]").value("JPN"))
                .andExpect(jsonPath("$.sites[?(@.id == 688)].category").value("cultural"))
                // 日本語名がない遺産は null（画面は英語名を出す。FR-SITE-03）
                .andExpect(jsonPath("$.sites[?(@.id == 1)].nameJa").value((Object) null))
                .andExpect(jsonPath("$.sites[?(@.id == 1)].nameEn").value("Galápagos Islands"))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/sites");
    }

    @Test
    void 国境をまたぐ遺産は国が複数() throws Exception {
        // ニンバ山厳正自然保護区（155）：コートジボワールとギニア
        mvc.perform(get("/api/sites").with(as(demo)))
                .andExpect(jsonPath("$.sites[?(@.id == 155)].countryCodes[0]").value("CIV"))
                .andExpect(jsonPath("$.sites[?(@.id == 155)].countryCodes[1]").value("GIN"));
    }

    @Test
    void ブラウザに1日覚えてもらい_変わっていなければ304() throws Exception {
        MvcResult r = mvc.perform(get("/api/sites").with(as(demo))).andExpect(status().isOk()).andReturn();
        String etag = r.getResponse().getHeader("ETag");
        assertThat(etag).isNotBlank();
        assertThat(r.getResponse().getHeader("Cache-Control")).contains("max-age=86400").contains("private");

        MvcResult again = mvc.perform(get("/api/sites").with(as(demo)).header("If-None-Match", etag))
                .andExpect(status().isNotModified()).andReturn();
        assertThat(again.getResponse().getContentAsString()).isEmpty();
        OpenApiContract.assertConforms(again, "get", "/sites");
    }

    @Test
    void 詳細には公式ページとWikipediaへのリンクと国の名前がある() throws Exception {
        MvcResult r = mvc.perform(get("/api/sites/{id}", TestData.KYOTO).with(as(demo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unescoUrl").value("https://whc.unesco.org/en/list/688"))
                .andExpect(jsonPath("$.wikipediaJaUrl").value(org.hamcrest.Matchers.startsWith("https://ja.wikipedia.org/wiki/")))
                .andExpect(jsonPath("$.countries[0].nameJa").value("日本"))
                .andExpect(jsonPath("$.countries[0].continent").value("Asia"))
                .andExpect(jsonPath("$.inscribedYear").value(1994))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/sites/{siteId}");
    }

    @Test
    void 位置や登録年がない遺産はnull() throws Exception {
        // セレンゲティ国立公園（156）：Wikidata の登録年が誤り（1960 年）だったので空にした（docs/db-design.md の 3.7 節）
        MvcResult r = mvc.perform(get("/api/sites/{id}", 156).with(as(demo)))
                .andExpect(jsonPath("$.inscribedYear").value((Object) null))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/sites/{siteId}");
    }

    @Test
    void ない遺産は404_未ログインは401() throws Exception {
        MvcResult r = mvc.perform(get("/api/sites/{id}", 999_999).with(as(demo)))
                .andExpect(status().isNotFound()).andReturn();
        OpenApiContract.assertConforms(r, "get", "/sites/{siteId}");
        mvc.perform(get("/api/sites")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/sites/{id}", TestData.KYOTO)).andExpect(status().isUnauthorized());
    }
}
