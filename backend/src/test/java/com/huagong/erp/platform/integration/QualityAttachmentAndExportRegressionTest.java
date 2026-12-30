package com.huagong.erp.platform.integration;

import com.alibaba.excel.EasyExcel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression coverage for:
 *  1. QUALITY attachment & custom-field permission prefix qua:inspection (was qc:inspection -> 403 for R_STOCK / R_ADMIN).
 *  2. Receivable Excel export keyword conditions matching list page (source_no and OPENING customer names, no false empty file).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class QualityAttachmentAndExportRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void qualityAttachmentsAndCustomFieldsAccessibleWithQuaInspectionPermissions() throws Exception {
        Long stockId = createUserWithRole("qua_stock", "R_STOCK");
        String stockToken = loginUsername(stockId);
        Long adminBossId = createUserWithRole("qua_admin", "R_ADMIN");
        String bossToken = loginUsername(adminBossId);

        long qcId = (System.nanoTime() & 0xffffffffL) + 660000000L;
        jdbc.update("""
                INSERT INTO qc_inspection (id, tenant_id, code, inspection_type, product_name, inspector_id, quantity, status)
                VALUES (?, 1, ?, 'INBOUND', '质检附件测试产品', ?, 10, 'PENDING')
                """, qcId, "QC-ATT-" + UUID.randomUUID().toString().substring(0, 8), stockId);

        // Guard: R_STOCK / R_ADMIN really do not hold nonexistent qc:inspection:* permission.
        Integer legacyPermCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_menu WHERE permission LIKE 'qc:inspection%'", Integer.class);
        assertThat(legacyPermCount).isZero();

        // List attachments: previously 403 for both R_STOCK and non-R_SUPER R_ADMIN.
        assertGetOk(stockToken, "/api/v1/files/attachments?bizType=QUALITY&bizId=" + qcId);
        assertGetOk(bossToken, "/api/v1/files/attachments?bizType=QUALITY&bizId=" + qcId);

        // Custom field values read & write through service permission guard.
        assertGetOk(stockToken, "/api/v1/system/custom-fields/values?entityType=QUALITY&entityId=" + qcId);
        assertGetOk(bossToken, "/api/v1/system/custom-fields/values?entityType=QUALITY&entityId=" + qcId);
    }

    @Test
    void receivableExportKeywordMatchesListPageForSourceNoAndOpeningCustomer() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String customerName = "期初导出客户" + suffix;
        String sourceNo = "OPEN-SRC-" + suffix;

        String customerId = postOk(adminToken, "/api/v1/crm/customers", Map.of(
                "name", customerName, "level", "NORMAL")).path("data").asText();
        long planId = (System.nanoTime() & 0xffffffffL) + 770000000L;
        jdbc.update("""
                INSERT INTO sal_payment_plan (id, tenant_id, contract_id, customer_id, seq, plan_date, ratio, amount, received_amount, status, source_type, source_no)
                VALUES (?, 1, NULL, ?, 1, ?, 1.0000, 500.0000, 0, 'PENDING', 'OPENING', ?)
                """, planId, Long.valueOf(customerId), LocalDate.now().plusDays(5), sourceNo);

        // 1) keyword matches source_no (and also customer name partially) without matching any contract code.
        assertPageAndExportCount(adminToken, sourceNo, 1);

        // 2) keyword matches customer name only (contractIds is empty because plan has no contract).
        assertPageAndExportCount(adminToken, customerName, 1);
    }

    @Test
    void softDeletedBusinessRecordIsRejectedByAttachmentAndCustomFieldGuard() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String customerId = postOk(adminToken, "/api/v1/crm/customers", Map.of(
                "name", "软删除守卫客户" + UUID.randomUUID().toString().substring(0, 8), "level", "NORMAL"))
                .path("data").asText();

        // Active record passes BizRecordGuard for attachments and custom-field values.
        assertGetOk(adminToken, "/api/v1/files/attachments?bizType=CUSTOMER&bizId=" + customerId);
        assertGetOk(adminToken, "/api/v1/system/custom-fields/values?entityType=CUSTOMER&entityId=" + customerId);

        // Soft-delete directly (bypasses service cascade so customer row simply has deleted_at set).
        jdbc.update("UPDATE crm_customer SET deleted_at = NOW(3) WHERE id = ?", Long.valueOf(customerId));

        String attachRes = mvc.perform(get("/api/v1/files/attachments")
                        .param("bizType", "CUSTOMER").param("bizId", customerId)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(attachRes).path("code").asText()).isNotEqualTo("0000");

        String cfRes = mvc.perform(get("/api/v1/system/custom-fields/values")
                        .param("entityType", "CUSTOMER").param("entityId", customerId)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(cfRes).path("code").asText()).isNotEqualTo("0000");
    }

    private void assertPageAndExportCount(String token, String keyword, int expectedRows) throws Exception {
        String pageRes = mvc.perform(get("/api/v1/finance/receivables")
                        .param("current", "1").param("size", "20").param("keyword", keyword)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode pageJson = objectMapper.readTree(pageRes);
        assertThat(pageJson.path("code").asText()).isEqualTo("0000");
        assertThat(pageJson.path("data").path("total").asInt()).isEqualTo(expectedRows);

        byte[] excelBytes = mvc.perform(get("/api/v1/finance/receivables/export")
                        .param("keyword", keyword)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<?> rows = EasyExcel.read(new ByteArrayInputStream(excelBytes)).headRowNumber(1).sheet(0).doReadSync();
        assertThat(rows).hasSize(expectedRows);
    }

    private void assertGetOk(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(objectMapper.readTree(body).path("code").asText()).as(url).isEqualTo("0000");
    }

    private Long createUserWithRole(String prefix, String roleCode) {
        long id = (System.nanoTime() & 0xffffffffL) + 880000000L;
        String username = prefix + "_" + String.valueOf(id).substring(String.valueOf(id).length() - 7);
        String adminHash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, 101, 1, 0)
                """, id, username, adminHash, prefix + "测试");
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = ? LIMIT 1", Long.class, roleCode);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", id, roleId);
        return id;
    }

    private String loginUsername(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("userName", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private JsonNode postOk(String token, String url, Object body) throws Exception {
        String res = mvc.perform(post(url).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(res);
    }
}
