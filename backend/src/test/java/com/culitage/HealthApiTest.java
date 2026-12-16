package com.culitage;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.culitage.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MockMvc で HTTP の API を呼ぶ、結合テストの最小のサンプル。
 *
 * <p>Phase 7 で API を作るときは、これと同じ形（{@link IntegrationTest} と MockMvc）で書く。
 * 権限のテストの書き方は docs/testing.md を参照。
 */
@IntegrationTest
class HealthApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void ヘルスチェックはUPを返す() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void infoは_ログインなしで_動いているコミットを返す() throws Exception {
        // CD は、これでデプロイが終わったか（新しいコミットに替わったか）を確かめる。手元では local
        mvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commit").value("local"));
    }

    @Test
    void ほかの監視用の情報は公開しない() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().is4xxClientError());
        mvc.perform(get("/actuator/beans")).andExpect(status().is4xxClientError());
    }
}
