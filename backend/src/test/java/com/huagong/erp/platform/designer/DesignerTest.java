package com.huagong.erp.platform.designer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DesignerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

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
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void printTemplateRendersServerSidePdf() throws Exception {
        String code = "PDF-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String created = mvc.perform(post("/api/v1/system/print-templates")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "CONTRACT",
                                "code", code,
                                "name", "PDF模板",
                                "content", "<h1>CONTRACT {{no}}</h1><p>{{amount}}</p>"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(created).path("data").asText();

        byte[] pdf = mvc.perform(post("/api/v1/system/print-templates/" + id + "/pdf")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "data", Map.of("no", "HT-001", "amount", "128000.00")))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Type",
                                org.hamcrest.Matchers.containsString("application/pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(500);

        mvc.perform(delete("/api/v1/system/print-templates/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void rendersPdfWithWatermarkAndBatchArchive() throws Exception {
        String code = "BATCH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String created = mvc.perform(post("/api/v1/system/print-templates")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "QUOTATION",
                                "code", code,
                                "name", "批量模板",
                                "content", "<h1>QUOTE {{no}}</h1>"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(created).path("data").asText();

        byte[] watermarked = mvc.perform(post("/api/v1/system/print-templates/" + id + "/pdf")
                        .param("watermark", "样例")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "data", Map.of("no", "Q-001")))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(watermarked, 0, 5)).isEqualTo("%PDF-");

        byte[] zip = mvc.perform(post("/api/v1/system/print-templates/pdf/batch")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "templateId", id,
                                "records", java.util.List.of(
                                        Map.of("no", "Q-001"),
                                        Map.of("no", "Q-002")),
                                "watermark", "批量",
                                "filenamePrefix", "报价单"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Type",
                                org.hamcrest.Matchers.containsString("application/zip")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(zip.length).isGreaterThan(1000);
        assertThat(new String(zip, 0, 2)).isEqualTo("PK");

        mvc.perform(delete("/api/v1/system/print-templates/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void customFieldDefinitionsAndValuesRoundTrip() throws Exception {
        String fieldKey = "designer_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String customerResponse = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "自定义字段客户_" + UUID.randomUUID(), "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String entityId = objectMapper.readTree(customerResponse).path("data").asText();
        String created = mvc.perform(post("/api/v1/system/custom-fields")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "CUSTOMER",
                                "fieldKey", fieldKey,
                                "label", "合同编号",
                                "fieldType", "TEXT",
                                "required", true,
                                "sort", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(created).path("data").asText();

        mvc.perform(get("/api/v1/system/custom-fields")
                        .param("entityType", "CUSTOMER")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.fieldKey == '" + fieldKey + "')]").exists());

        mvc.perform(put("/api/v1/system/custom-fields/values")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "CUSTOMER",
                                "entityId", entityId,
                                "values", Map.of(fieldKey, "HT-001")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        String values = mvc.perform(get("/api/v1/system/custom-fields/values")
                        .param("entityType", "CUSTOMER")
                        .param("entityId", entityId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(values).path("data").path("values")
                .path(fieldKey).asText()).isEqualTo("HT-001");

        mvc.perform(delete("/api/v1/system/custom-fields/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void requiredCustomFieldRejectsBlankValue() throws Exception {
        String fieldKey = "req_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        mvc.perform(post("/api/v1/system/custom-fields")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "LEAD",
                                "fieldKey", fieldKey,
                                "label", "必填字段",
                                "fieldType", "TEXT",
                                "required", true))))
                .andExpect(status().isOk());

        mvc.perform(put("/api/v1/system/custom-fields/values")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "LEAD",
                                "entityId", "990002",
                                "values", Map.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    @Test
    void printTemplateRendersAndEscapesPlaceholders() throws Exception {
        String code = "TPL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String created = mvc.perform(post("/api/v1/system/print-templates")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "CONTRACT",
                                "code", code,
                                "name", "测试合同模板",
                                "content", "<p>{{no}} / {{name}} / {{missing}}</p>"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(created).path("data").asText();

        String rendered = mvc.perform(post("/api/v1/system/print-templates/" + id + "/render")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "data", Map.of("no", "HT-001", "name", "<script>alert(1)</script>")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String html = objectMapper.readTree(rendered).path("data").path("html").asText();
        assertThat(html).contains("HT-001");
        assertThat(html).contains("&lt;script&gt;");
        assertThat(html).doesNotContain("<script>");
        assertThat(objectMapper.readTree(rendered).path("data").path("missing").get(0).asText())
                .isEqualTo("missing");

        mvc.perform(get("/api/v1/system/print-templates")
                        .param("bizType", "CONTRACT")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '" + code + "')]").exists());

        mvc.perform(delete("/api/v1/system/print-templates/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());
    }
}
