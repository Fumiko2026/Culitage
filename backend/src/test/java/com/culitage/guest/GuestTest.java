package com.culitage.guest;

import static com.culitage.support.TestAuth.anonymousWithCsrf;
import static com.culitage.support.TestAuth.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.storage.ObjectStorage;
import com.culitage.support.IntegrationTest;
import com.culitage.support.TestData;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** ゲスト（FR-AUTH-04、05） */
@IntegrationTest
class GuestTest {

    @Autowired MockMvc mvc;
    @Autowired TestData data;
    @Autowired GuestDemo demo;
    @Autowired JdbcClient jdbc;
    @Autowired ObjectStorage storage;

    @BeforeEach
    void setUp() throws Exception {
        data.clean();
        demo.reset();
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/auth/login").with(anonymousWithCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginId\":\"culitage_guest\",\"password\":\"" + password + "\"}"));
    }

    private UUID demoBrigade() throws Exception {
        String body = mvc.perform(get("/api/brigades").with(as(Guest.ID))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Integer>read(body, "$.length()")).isEqualTo(1);
        return UUID.fromString(JsonPath.read(body, "$[0].id"));
    }

    @Test
    void 公開のIDとパスワードでログインでき_見本の旅団が見える() throws Exception {
        login("sekai-gohan").andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("ゲスト"));
        UUID brigade = demoBrigade();
        mvc.perform(get("/api/brigades/{id}/posts", brigade).with(as(Guest.ID))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].dishName").value("だし巻き卵"))
                .andExpect(jsonPath("$.items[0].photos.length()").value(1));
        assertThat(jdbc.sql("SELECT storage_key FROM photos").query(String.class).list()).hasSize(4)
                .allSatisfy(key -> assertThat(storage.size(key)).isPresent());
    }

    @Test
    void ログインの失敗が続いても_ゲストは止められない() throws Exception {
        for (int i = 0; i < 6; i++) {
            login("wrong-password").andExpect(status().isUnauthorized());
        }
        login("sekai-gohan").andExpect(status().isOk());
    }

    @Test
    void みんなで使うアカウントなので_できない操作がある() throws Exception {
        UUID brigade = demoBrigade();
        UUID leader = data.user("leader");
        UUID real = data.brigade(leader);
        UUID invite = data.invite(real, leader);

        for (var request : java.util.List.of(
                patch("/api/me").contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"いたずら\"}"),
                post("/api/brigades/{id}/invites", brigade),
                post("/api/brigades/{id}/leave", brigade),
                post("/api/invites/{id}/accept", invite))) {
            mvc.perform(request.with(as(Guest.ID))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("GUEST_FORBIDDEN"));
        }
        // 本物の旅団は、ゲストには見えないまま
        mvc.perform(get("/api/brigades/{id}", real).with(as(Guest.ID))).andExpect(status().isNotFound());
    }

    @Test
    void 作り直すと_ゲストの投稿と旅団は消え_ほかの人のデータは残る() throws Exception {
        UUID brigade = demoBrigade();
        UUID post = data.post(brigade, Guest.ID, TestData.MACAO, "ゲストの料理");
        data.photo(post, Guest.ID, 1);
        data.brigade(Guest.ID, "ゲストが作った旅団");
        UUID user = data.user("real_user");
        UUID real = data.brigade(user, "本物の旅団");
        UUID realPost = data.post(real, user, TestData.KYOTO, "本物の料理");
        data.photo(realPost, user, 1);

        demo.reset();

        assertThat(demoBrigade()).isNotEqualTo(brigade);
        assertThat(data.count("brigades")).isEqualTo(2);
        assertThat(data.count("posts")).isEqualTo(5);
        assertThat(data.count("photos")).isEqualTo(5);
        mvc.perform(get("/api/posts/{id}", realPost).with(as(user))).andExpect(status().isOk());
        mvc.perform(get("/api/posts/{id}", post).with(as(Guest.ID))).andExpect(status().isNotFound());
        // 見本の絵は、作り直したあとも残っている
        assertThat(storage.size("guest-demo/pasta.jpg")).isPresent();
    }

    @Test
    void 同じユーザーIDをほかの人が使っていたら_その人に触らずゲストを作らない() throws Exception {
        data.clean();
        UUID owner = data.user("Culitage_Guest", "先に登録した人");
        demo.reset();
        assertThat(jdbc.sql("SELECT id FROM users").query(UUID.class).list()).containsExactly(owner);
    }
}
