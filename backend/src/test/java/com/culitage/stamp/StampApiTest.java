package com.culitage.stamp;

import static com.culitage.support.TestAuth.as;
import static com.culitage.support.TestData.ANGKOR;
import static com.culitage.support.TestData.KYOTO;
import static com.culitage.support.TestData.MACAO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** スタンプと地図の色（FR-MAP-01、02、04、05）。 */
@IntegrationTest
class StampApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    UUID demo;
    UUID kenta;
    UUID outsider;
    UUID brigade;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo");
        kenta = data.user("kenta");
        outsider = data.user("outsider");
        brigade = data.brigade(demo);
        data.member(brigade, kenta);
    }

    @Test
    void 投稿のある遺産がスタンプになり_その国に色が付く() throws Exception {
        OffsetDateTime t = OffsetDateTime.parse("2026-12-01T00:00:00Z");
        data.post(brigade, demo, KYOTO, "湯豆腐", t);
        data.post(brigade, kenta, KYOTO, "抹茶パフェ", t.plusDays(1)); // 同じ遺産は 1 つ
        data.post(brigade, kenta, MACAO, "エッグタルト", t.plusDays(2));
        data.post(brigade, kenta, 155, "フフ", t.plusDays(3)); // ニンバ山：コートジボワールとギニア
        data.post(data.brigade(outsider), outsider, ANGKOR, "アモック", t); // ほかの旅団の投稿は数えない

        MvcResult r = mvc.perform(get("/api/brigades/{id}/stamps", brigade).with(as(kenta)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stampCount").value(3))
                .andExpect(jsonPath("$.countryCount").value(4))
                .andExpect(jsonPath("$.totalSites").value(1273))
                .andExpect(jsonPath("$.stamps[0].siteId").value(KYOTO))
                .andExpect(jsonPath("$.stamps[0].postCount").value(2))
                .andExpect(jsonPath("$.stamps[0].firstPostedAt").value("2026-12-01T00:00:00Z"))
                .andExpect(jsonPath("$.countryCodes").value(org.hamcrest.Matchers.contains("CHN", "CIV", "GIN", "JPN")))
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/stamps");
    }

    @Test
    void 投稿がなければ0() throws Exception {
        MvcResult r = mvc.perform(get("/api/brigades/{id}/stamps", brigade).with(as(demo)))
                .andExpect(jsonPath("$.stampCount").value(0))
                .andExpect(jsonPath("$.countryCodes").isEmpty())
                .andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/stamps");
    }

    @Test
    void 投稿がすべて消えた遺産のスタンプは消える() throws Exception {
        UUID p = data.post(brigade, kenta, MACAO, "エッグタルト");
        data.photo(p, kenta, 1);
        mvc.perform(get("/api/brigades/{id}/stamps", brigade).with(as(demo))).andExpect(jsonPath("$.stampCount").value(1));
        mvc.perform(delete("/api/posts/{id}", p).with(as(kenta))).andExpect(status().isNoContent());
        mvc.perform(get("/api/brigades/{id}/stamps", brigade).with(as(demo)))
                .andExpect(jsonPath("$.stampCount").value(0)).andExpect(jsonPath("$.countryCount").value(0));
    }

    @Test
    void 旅団の外の人は404_未ログインは401() throws Exception {
        MvcResult r = mvc.perform(get("/api/brigades/{id}/stamps", brigade).with(as(outsider)))
                .andExpect(status().isNotFound()).andReturn();
        OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}/stamps");
        mvc.perform(get("/api/brigades/{id}/stamps", brigade)).andExpect(status().isUnauthorized());
    }
}
