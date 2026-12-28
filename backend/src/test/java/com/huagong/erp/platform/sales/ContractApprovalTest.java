package com.huagong.erp.platform.sales;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contract submission now starts the CONTRACT approval flow: approval activates the
 * contract, rejection sends it back to DRAFT.
 */
@SpringBootTest(properties = {
        "app.approval.enabled=true",
        "app.approval.callback-token=test-callback-token"
})
@AutoConfigureMockMvc
@Transactional
class ContractApprovalTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void approvedContractBecomesActive() throws Exception {
        String contractId = createContract();
        perform("/api/v1/sales/contracts/" + contractId + "/submit");

        assertThat(getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("status").asText()).isEqualTo("PENDING");

        String instanceId = pendingInstance(contractId);
        assertThat(instanceId).isNotNull();

        mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意生效"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("status").asText()).isEqualTo("ACTIVE");
    }

    @Test
    void rejectedContractReturnsToDraft() throws Exception {
        String contractId = createContract();
        perform("/api/v1/sales/contracts/" + contractId + "/submit");

        String instanceId = pendingInstance(contractId);
        assertThat(instanceId).isNotNull();

        mvc.perform(post("/api/v1/approvals/" + instanceId + "/reject")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "价格需调整"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("status").asText()).isEqualTo("DRAFT");
        assertThat(contract.path("remark").asText()).contains("价格需调整");
    }

    private String createContract() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "合同审批客户_" + suffix, "type", "COMPANY", "status", 1));
        return postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "合同审批测试_" + suffix,
                "type", "PRODUCT",
                "taxRate", new BigDecimal("0"),
                "items", List.of(Map.of(
                        "productName", "产品A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", new BigDecimal("0")))));
    }

    private String pendingInstance(String contractId) {
        List<String> ids = jdbc.queryForList("""
                SELECT CAST(id AS CHAR) FROM sys_approval_instance
                WHERE tenant_id = 1 AND biz_type = 'CONTRACT' AND biz_id = ?
                  AND status = 'PENDING' AND deleted_at IS NULL
                ORDER BY id DESC LIMIT 1
                """, String.class, Long.parseLong(contractId));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private void perform(String url) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String postForId(String url, Object body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }
}
