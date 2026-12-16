package com.culitage.brigade;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static com.culitage.support.TestData.KYOTO;
import static com.culitage.support.TestData.MACAO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** お題（FR-TEAM-06、07）。団員ならだれでも決められ、決めた人と日時が残る。 */
@IntegrationTest
class TopicApiTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;

    UUID demo;
    UUID kenta;
    UUID outsider;
    UUID brigade;

    @BeforeEach
    void setUp() {
        data.clean();
        demo = data.user("demo", "デモ");
        kenta = data.user("kenta", "けんた");
        outsider = data.user("outsider", "そと");
        brigade = data.brigade(demo);
        data.member(brigade, kenta);
    }

    MvcResult setTopic(UUID user, String body) throws Exception {
        MvcResult r = mvc.perform(put("/api/brigades/{id}/topic", brigade).with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        OpenApiContract.assertConforms(r, "put", "/brigades/{brigadeId}/topic");
        return r;
    }

    @Test
    void 団員はお題を決められ_決めた人が残る() throws Exception {
        MvcResult r = setTopic(kenta, "{\"siteId\":%d}".formatted(MACAO));
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo)))
                .andExpect(jsonPath("$.topic.site.id").value(MACAO))
                .andExpect(jsonPath("$.topic.setBy.displayName").value("けんた"))
                .andExpect(jsonPath("$.topic.clearedBy").value((Object) null));
        org.assertj.core.api.Assertions.assertThat(r.getResponse().getStatus()).isEqualTo(200);
        // 団長が変えると、決めた人も変わる
        setTopic(demo, "{\"siteId\":%d}".formatted(KYOTO));
        mvc.perform(get("/api/brigades", brigade).with(as(kenta))).andExpect(jsonPath("$[0].topicSite.id").value(KYOTO));
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(kenta)))
                .andExpect(jsonPath("$.topic.setBy.displayName").value("デモ"));
    }

    @Test
    void お題を決める前の投稿ではクリアにならず_後の投稿でクリアになる() throws Exception {
        data.post(brigade, kenta, MACAO, "エッグタルト", OffsetDateTime.now().minusDays(1));
        setTopic(demo, "{\"siteId\":%d}".formatted(MACAO));
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo))).andExpect(jsonPath("$.topic.clearedBy").value((Object) null));
        data.post(brigade, kenta, MACAO, "ミンチー", OffsetDateTime.now().plusSeconds(1));
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo)))
                .andExpect(jsonPath("$.topic.clearedBy.dishName").value("ミンチー"));
    }

    @Test
    void ない遺産は400_旅団の外の人は404_未ログインは401() throws Exception {
        for (String bad : new String[] {"{\"siteId\":999999}", "{}", "{\"siteId\":\"x\"}"}) {
            org.assertj.core.api.Assertions.assertThat(setTopic(demo, bad).getResponse().getStatus()).as(bad).isEqualTo(400);
        }
        org.assertj.core.api.Assertions.assertThat(setTopic(outsider, "{\"siteId\":%d}".formatted(MACAO))
                .getResponse().getStatus()).isEqualTo(404);
        mvc.perform(put("/api/brigades/{id}/topic", brigade).with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"siteId\":%d}".formatted(MACAO))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo))).andExpect(jsonPath("$.topic").value((Object) null));
    }
}
