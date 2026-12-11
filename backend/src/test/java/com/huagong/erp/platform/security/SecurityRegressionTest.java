package com.huagong.erp.platform.security;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Negative tests for recycle bin, attachments, custom fields, IDOR and the
 * company header. These are the paths that were reachable without the owning
 * module's permission before the security fixes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityRegressionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private String salesToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin", "Admin@123");
        salesToken = login("sales01", "Admin@123");
    }

    @Test
    void recycleBinRequiresPermission() throws Exception {
        mvc.perform(get("/api/v1/recycle-bin")
                        .param("entity", "customers")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(get("/api/v1/recycle-bin")
                        .param("entity", "customers")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void attachmentDownloadRequiresOwningRecordAccess() throws Exception {
        String adminCustomer = postForId("/api/v1/crm/customers", adminToken,
                Map.of("name", "管理员客户_" + suffix(), "status", 1));
        MockMultipartFile file = new MockMultipartFile(
                "file", "private.txt", "text/plain", "private".getBytes());
        String upload = mvc.perform(multipart("/api/v1/files/attachments")
                        .file(file)
                        .param("bizType", "CUSTOMER")
                        .param("bizId", adminCustomer)
                        .header(AUTH, "Bearer " + adminToken))
                .andReturn().getResponse().getContentAsString();
        String fileId = objectMapper.readTree(upload).path("data").path("fileId").asText();
        assertThat(fileId).isNotBlank();

        mvc.perform(get("/api/v1/files/" + fileId)
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(get("/api/v1/files/" + fileId)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void customFieldValuesRespectRecordOwnership() throws Exception {
        String fieldKey = "sec_" + suffix();
        mvc.perform(post("/api/v1/system/custom-fields")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "CUSTOMER", "fieldKey", fieldKey,
                                "label", "安全字段", "fieldType", "TEXT", "required", false))))
                .andExpect(jsonPath("$.code").value("0000"));

        String adminCustomer = postForId("/api/v1/crm/customers", adminToken,
                Map.of("name", "字段客户_" + suffix(), "status", 1));
        mvc.perform(put("/api/v1/system/custom-fields/values")
                        .header(AUTH, "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "CUSTOMER", "entityId", adminCustomer,
                                "values", Map.of(fieldKey, "x")))))
                .andExpect(jsonPath("$.code").value("A0403"));

        String ownCustomer = postForId("/api/v1/crm/customers", salesToken,
                Map.of("name", "自己客户_" + suffix(), "status", 1));
        mvc.perform(put("/api/v1/system/custom-fields/values")
                        .header(AUTH, "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "entityType", "CUSTOMER", "entityId", ownCustomer,
                                "values", Map.of(fieldKey, "ok")))))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void selfSalesCannotReadAnotherOwnersCustomerById() throws Exception {
        String adminCustomer = postForId("/api/v1/crm/customers", adminToken,
                Map.of("name", "他人客户_" + suffix(), "status", 1));
        mvc.perform(get("/api/v1/crm/customers/" + adminCustomer)
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("A0404"));

        String ownCustomer = postForId("/api/v1/crm/customers", salesToken,
                Map.of("name", "我的客户_" + suffix(), "status", 1));
        mvc.perform(get("/api/v1/crm/customers/" + ownCustomer)
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void forgedCompanyHeaderIsRejected() throws Exception {
        Long defaultCompany = jdbc.queryForObject("""
                SELECT id FROM sys_company WHERE tenant_id = 1 AND is_default = 1
                  AND deleted_at IS NULL LIMIT 1
                """, Long.class);
        String companyB = postForId("/api/v1/system/companies", adminToken, Map.of(
                "code", "SEC_" + suffix(), "name", "安全乙公司", "status", 1, "isDefault", false));

        // Restrict sales01 to the default company.
        jdbc.update("DELETE FROM sys_user_company WHERE user_id = 1002");
        jdbc.update("INSERT INTO sys_user_company (tenant_id, user_id, company_id) VALUES (1, 1002, ?)",
                defaultCompany);

        mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + salesToken)
                        .header("X-Company-Id", companyB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + adminToken)
                        .header("X-Company-Id", companyB))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private String postForId(String url, String token, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
