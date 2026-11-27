package com.huagong.erp.platform.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpenApiTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void scopedApiKeyAccessAndRotation() throws Exception {
        JsonNode created = createKey("READ_CUSTOMERS");
        String accessKey = created.path("accessKey").asText();
        String secret = created.path("secret").asText();

        mvc.perform(get("/api/open/v1/customers")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", secret))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.records").isArray());

        mvc.perform(get("/api/open/v1/contracts")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", secret))
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(get("/api/open/v1/customers")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", "wrong"))
                .andExpect(jsonPath("$.code").value("A0400"));

        String id = created.path("id").asText();
        JsonNode rotated = postJson("/api/v1/system/api-keys/" + id + "/rotate", Map.of());
        String newSecret = rotated.path("data").path("secret").asText();
        mvc.perform(get("/api/open/v1/customers")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", secret))
                .andExpect(jsonPath("$.code").value("A0400"));
        mvc.perform(get("/api/open/v1/customers")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", newSecret))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void disabledKeyIsRejectedAndInvalidScopeFails() throws Exception {
        mvc.perform(post("/api/v1/system/api-keys")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "非法权限_" + suffix(),
                                "scopes", "DELETE_EVERYTHING"))))
                .andExpect(jsonPath("$.code").value("A0400"));

        JsonNode created = createKey("READ_RECEIVABLES");
        String id = created.path("id").asText();
        String accessKey = created.path("accessKey").asText();
        String secret = created.path("secret").asText();
        mvc.perform(put("/api/v1/system/api-keys/" + id)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "停用 Key",
                                "scopes", "READ_RECEIVABLES",
                                "status", 0))))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(get("/api/open/v1/receivables")
                        .header("X-Api-Key", accessKey)
                        .header("X-Api-Secret", secret))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private JsonNode createKey(String scopes) throws Exception {
        return postJson("/api/v1/system/api-keys", Map.of(
                "name", "测试应用_" + suffix(),
                "scopes", scopes,
                "status", 1)).path("data");
    }

    private JsonNode postJson(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
