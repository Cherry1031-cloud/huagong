package com.huagong.erp.platform.quality;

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

import java.math.BigDecimal;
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
class InspectionControllerTest {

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
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void createsSamplesAndCompletesInspection() throws Exception {
        String product = "质检样品_" + suffix();
        String created = mvc.perform(post("/api/v1/quality/inspections")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "inspectionType", "INCOMING",
                                "productName", product,
                                "batchNo", "QC-B1",
                                "quantity", new BigDecimal("100"),
                                "aql", new BigDecimal("1.5")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(created).path("data").asText();

        JsonNode view = getJson("/api/v1/quality/inspections/" + id).path("data");
        assertThat(view.path("code").asText()).startsWith("QC");
        assertThat(view.path("status").asText()).isEqualTo("PENDING");
        assertThat(view.path("sampleSize").asDouble()).isEqualTo(10);
        assertThat(view.path("acceptanceNumber").asDouble()).isEqualTo(0);

        mvc.perform(put("/api/v1/quality/inspections/" + id)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "inspectionType", "INCOMING",
                                "productName", product,
                                "batchNo", "QC-B1",
                                "quantity", new BigDecimal("100"),
                                "aql", new BigDecimal("1.5"),
                                "status", "PASSED",
                                "conclusion", "外观与指标合格"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode passed = getJson("/api/v1/quality/inspections/" + id).path("data");
        assertThat(passed.path("status").asText()).isEqualTo("PASSED");
        assertThat(passed.path("inspectedAt").isNull()).isFalse();
        assertThat(passed.path("inspectorName").asText()).isEqualTo("系统管理员");

        JsonNode byBatch = getJson("/api/v1/quality/inspections?keyword=QC-B1").path("data");
        assertThat(byBatch.path("total").asInt()).isEqualTo(1);
        JsonNode byProduct = getJson("/api/v1/quality/inspections?keyword=" + product).path("data");
        assertThat(byProduct.path("total").asInt()).isEqualTo(1);

        mvc.perform(delete("/api/v1/quality/inspections/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void rejectsSampleLargerThanQuantity() throws Exception {
        mvc.perform(post("/api/v1/quality/inspections")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "inspectionType", "OUTGOING",
                                "productName", "超抽样_" + suffix(),
                                "quantity", new BigDecimal("5"),
                                "sampleSize", new BigDecimal("10")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }


    @Test
    void createsAndIssuesCoaAndMaintainsMsds() throws Exception {
        String created = mvc.perform(post("/api/v1/quality/inspections")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "inspectionType", "INCOMING",
                                "productName", "COA产品_" + suffix(),
                                "batchNo", "COA-B1",
                                "quantity", new BigDecimal("100"),
                                "status", "PASSED"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String lotId = objectMapper.readTree(created).path("data").asText();

        String coaCreated = mvc.perform(post("/api/v1/quality/coa")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("lotId", lotId))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String coaId = objectMapper.readTree(coaCreated).path("data").asText();
        JsonNode coa = getJson("/api/v1/quality/coa/" + coaId).path("data");
        assertThat(coa.path("code").asText()).startsWith("COA");
        assertThat(coa.path("content").asText()).contains("COA");

        mvc.perform(post("/api/v1/quality/coa/" + coaId + "/issue")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/quality/coa/" + coaId).path("data")
                .path("status").asText()).isEqualTo("ISSUED");

        String msdsCreated = mvc.perform(post("/api/v1/quality/msds")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productName", "MSDS产品_" + suffix(),
                                "docVersion", "V1.0",
                                "content", "危险品安全技术说明书"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String msdsId = objectMapper.readTree(msdsCreated).path("data").asText();
        mvc.perform(put("/api/v1/quality/msds/" + msdsId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productName", "MSDS产品更新",
                                "docVersion", "V2.0",
                                "content", "更新后的说明书"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode list = getJson("/api/v1/quality/msds?keyword=MSDS产品更新").path("data");
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.get(0).path("doc_version").asText()).isEqualTo("V2.0");
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
