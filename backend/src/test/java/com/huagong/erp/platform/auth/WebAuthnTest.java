package com.huagong.erp.platform.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebAuthnTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void registrationOptionsAndEmptyCredentialList() throws Exception {
        String token = login();
        String response = mvc.perform(post("/api/v1/auth/webauthn/register/options")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = objectMapper.readTree(response).path("data");
        assertThat(data.path("challengeId").asText()).isNotBlank();
        assertThat(data.path("publicKey").path("challenge").asText()).isNotBlank();
        assertThat(data.path("publicKey").path("rp").path("id").asText()).isEqualTo("localhost");
        assertThat(data.path("publicKey").path("user").path("name").asText()).isEqualTo("admin");

        mvc.perform(get("/api/v1/auth/webauthn/credentials")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void loginOptionsRequireRegisteredPasskey() throws Exception {
        mvc.perform(post("/api/v1/auth/webauthn/login/options")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "tenantCode", "default"))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private String login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }
}
