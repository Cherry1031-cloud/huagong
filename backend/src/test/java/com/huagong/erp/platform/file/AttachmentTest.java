package com.huagong.erp.platform.file;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttachmentTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void uploadsListsAndDeletesAttachment() throws Exception {
        String customerId = postForId("/api/v1/crm/customers", token,
                Map.of("name", "附件客户_" + suffix(), "status", 1));
        MockMultipartFile file = new MockMultipartFile(
                "file", "contract.txt", "text/plain", "合同扫描件".getBytes());

        String upload = mvc.perform(multipart("/api/v1/files/attachments")
                        .file(file)
                        .param("bizType", "CUSTOMER")
                        .param("bizId", customerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode uploaded = objectMapper.readTree(upload);
        assertThat(uploaded.path("code").asText()).isEqualTo("0000");
        String attachmentId = uploaded.path("data").path("id").asText();
        assertThat(uploaded.path("data").path("name").asText()).isEqualTo("contract.txt");

        JsonNode list = getJson("/api/v1/files/attachments?bizType=CUSTOMER&bizId=" + customerId);
        assertThat(list.path("data").toString()).contains("contract.txt");
        assertThat(list.path("data").get(0).path("url").asText()).startsWith("/api/v1/files/");

        mvc.perform(delete("/api/v1/files/attachments/" + attachmentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        JsonNode after = getJson("/api/v1/files/attachments?bizType=CUSTOMER&bizId=" + customerId);
        assertThat(after.path("data").size()).isZero();
    }

    @Test
    void enforcesOwningModulePermissionForAttachments() throws Exception {
        String salesToken = loginAs("sales01");
        String customerId = postForId("/api/v1/crm/customers", salesToken,
                Map.of("name", "销售附件客户_" + suffix(), "status", 1));
        MockMultipartFile file = new MockMultipartFile(
                "file", "quote.txt", "text/plain", "报价附件".getBytes());

        mvc.perform(multipart("/api/v1/files/attachments")
                        .file(file)
                        .param("bizType", "CUSTOMER")
                        .param("bizId", customerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(objectMapper.readTree(
                        result.getResponse().getContentAsString()).path("code").asText())
                        .isEqualTo("0000"));

        mvc.perform(multipart("/api/v1/files/attachments")
                        .file(new MockMultipartFile("file", "invoice.txt", "text/plain", "x".getBytes()))
                        .param("bizType", "INVOICE")
                        .param("bizId", customerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(objectMapper.readTree(
                        result.getResponse().getContentAsString()).path("code").asText())
                        .isNotEqualTo("0000"));
    }

    private String postForId(String url, String authToken, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        assertThat(json.path("code").asText()).isEqualTo("0000");
        return json.path("data").asText();
    }

    private static String suffix() {
        return java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String loginAs(String username) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }
}
