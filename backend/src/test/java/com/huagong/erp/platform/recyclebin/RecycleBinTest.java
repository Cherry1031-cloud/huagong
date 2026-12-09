package com.huagong.erp.platform.recyclebin;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecycleBinTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private RecycleBinService recycleBinService;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void restoreAndBatchPurgeCustomer() throws Exception {
        String name = "回收站客户_" + UUID.randomUUID().toString().substring(0, 8);
        String id = postForId("/api/v1/crm/customers", Map.of("name", name, "status", 1));
        mvc.perform(delete("/api/v1/crm/customers/" + id).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode page = getJson("/api/v1/recycle-bin", "entity", "customers", "keyword", name);
        assertThat(page.path("data").path("total").asLong()).isEqualTo(1);
        String deletedId = page.path("data").path("records").get(0).path("id").asText();

        mvc.perform(post("/api/v1/recycle-bin/customers/" + deletedId + "/restore")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(get("/api/v1/crm/customers/" + deletedId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(delete("/api/v1/crm/customers/" + deletedId).header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String purge = mvc.perform(post("/api/v1/recycle-bin/customers/batch-purge")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ids", List.of(Long.parseLong(deletedId))))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(purge).path("data").asInt()).isEqualTo(1);
        assertThat(getJson("/api/v1/recycle-bin", "entity", "customers", "keyword", name)
                .path("data").path("total").asLong()).isZero();
    }

    @Test
    void retentionCleanupPurgesOnlyExpiredRows() throws Exception {
        String oldName = "过期回收_" + UUID.randomUUID().toString().substring(0, 8);
        String freshName = "新回收_" + UUID.randomUUID().toString().substring(0, 8);
        String oldId = postForId("/api/v1/crm/customers", Map.of("name", oldName, "status", 1));
        String freshId = postForId("/api/v1/crm/customers", Map.of("name", freshName, "status", 1));
        mvc.perform(delete("/api/v1/crm/customers/" + oldId).header(AUTH, "Bearer " + token));
        mvc.perform(delete("/api/v1/crm/customers/" + freshId).header(AUTH, "Bearer " + token));
        jdbc.update("UPDATE crm_customer SET deleted_at = DATE_SUB(NOW(3), INTERVAL 60 DAY)"
                + " WHERE id = ?", Long.parseLong(oldId));

        int deleted = recycleBinService.cleanupExpired(30, 200);
        assertThat(deleted).isGreaterThanOrEqualTo(1);
        assertThat(getJson("/api/v1/recycle-bin", "entity", "customers", "keyword", oldName)
                .path("data").path("total").asLong()).isZero();
        assertThat(getJson("/api/v1/recycle-bin", "entity", "customers", "keyword", freshName)
                .path("data").path("total").asLong()).isEqualTo(1);
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return objectMapper.readTree(mvc.perform(request)
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString());
    }
}
