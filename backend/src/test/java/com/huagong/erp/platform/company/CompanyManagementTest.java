package com.huagong.erp.platform.company;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompanyManagementTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminToken;

    @BeforeEach
    void login() throws Exception {
        adminToken = token("admin", "Admin@123");
    }

    @Test
    void tenantAdminManagesOwnCompanies() throws Exception {
        String code = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String response = mvc.perform(post("/api/v1/system/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "测试公司-" + code,
                                "sort", 9,
                                "status", 1))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(response);
        assertThat(created.path("code").asText()).isEqualTo("0000");
        String id = created.path("data").asText();

        JsonNode list = getJson("/api/v1/system/companies/current");
        assertThat(list.path("code").asText()).isEqualTo("0000");
        assertThat(list.path("data").toString()).contains(code);

        mvc.perform(put("/api/v1/system/companies/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "测试公司-改名",
                                "sort", 9,
                                "status", 1,
                                "isDefault", false))))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/v1/system/companies/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());

        JsonNode after = getJson("/api/v1/system/companies/current");
        assertThat(after.path("data").toString()).doesNotContain(code);
    }

    @Test
    void defaultCompanyCannotBeDeleted() throws Exception {
        JsonNode list = getJson("/api/v1/system/companies/current");
        String defaultId = null;
        for (JsonNode company : list.path("data")) {
            if (company.path("isDefault").asBoolean()) {
                defaultId = company.path("id").asText();
                break;
            }
        }
        assertThat(defaultId).isNotNull();

        String response = mvc.perform(delete("/api/v1/system/companies/" + defaultId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(response).path("code").asText()).isNotEqualTo("0000");
    }

    @Test
    void salesUserCannotManageCompanies() throws Exception {
        String salesToken = token("sales01", "Admin@123");
        String response = mvc.perform(get("/api/v1/system/companies/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(response).path("code").asText()).isEqualTo("A0403");
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    @Test
    void groupRoleSeesEveryCompanyInTenant() throws Exception {
        String code = "g" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String companyResponse = mvc.perform(post("/api/v1/system/companies")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code, "name", "集团测试公司", "status", 1))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String companyId = objectMapper.readTree(companyResponse).path("data").asText();

        long userId = 3111L;
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash,
                    real_name, status)
                VALUES (?, 1, 'group_admin_test', ?, '集团管理员', 1)
                """, userId, passwordEncoder.encode("Admin@123"));
        Long roleId = jdbc.queryForObject(
                "SELECT id FROM sys_role WHERE tenant_id = 1 AND code = 'R_GROUP'",
                Long.class);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)",
                userId, roleId);

        String groupToken = token("group_admin_test", "Admin@123");
        JsonNode companies = mvc.perform(get("/api/v1/system/companies/my")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groupToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body));
        assertThat(companies.path("code").asText()).isEqualTo("0000");
        assertThat(companies.path("data").toString()).contains(code);

        String customerName = "集团客户_" + code;
        String customerResponse = mvc.perform(post("/api/v1/crm/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groupToken)
                        .header("X-Company-Id", companyId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyId", companyId, "name", customerName, "status", 1))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(customerResponse).path("code").asText())
                .isEqualTo("0000");

        JsonNode scoped = mvc.perform(get("/api/v1/crm/customers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groupToken)
                        .header("X-Company-Id", companyId)
                        .param("keyword", customerName))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body));
        assertThat(scoped.path("data").path("total").asLong()).isEqualTo(1);

        String accountName = "集团账户_" + code;
        mvc.perform(post("/api/v1/finance/bank-accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groupToken)
                        .header("X-Company-Id", companyId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyId", companyId, "name", accountName,
                                "accountNo", "6222" + code, "glAccountCode", "1002",
                                "currency", "CNY", "status", 1))))
                .andExpect(status().isOk());

        JsonNode accounts = mvc.perform(get("/api/v1/finance/bank-accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + groupToken)
                        .header("X-Company-Id", companyId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body));
        assertThat(accounts.path("data").path("records").toString()).contains(accountName);
    }

    private String token(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        assertThat(node.path("code").asText()).isEqualTo("0000");
        return node.path("data").path("token").asText();
    }
}
