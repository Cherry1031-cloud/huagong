package com.huagong.erp.platform.tenant;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String platformToken;

    @BeforeEach
    void setUp() throws Exception {
        platformToken = login(null, "admin", "Admin@123");
    }

    @Test
    void createsTenantAndIsolatesData() throws Exception {
        String code = "t" + suffix();
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "测试租户_" + suffix(),
                                "adminUsername", "admin",
                                "adminPassword", "Tenant@123",
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        String tenantToken = login(code, "admin", "Tenant@123");
        assertThat(tenantToken).isNotBlank();

        JsonNode emptyCustomers = getJson("/api/v1/crm/customers", tenantToken,
                "current", "1", "size", "10").path("data");
        assertThat(emptyCustomers.path("total").asInt()).isZero();

        JsonNode routes = getJson("/api/v1/route/getUserRoutes", tenantToken).path("data");
        assertThat(routes.path("routes").isArray()).isTrue();
        assertThat(routes.path("routes").size()).isGreaterThan(0);
        assertThat(routes.toString()).doesNotContain("system_tenant");
        assertThat(routes.toString()).doesNotContain("system_open_api");
        assertThat(routes.toString()).doesNotContain("system_menu");
        assertThat(routes.toString()).doesNotContain("system_dict");
        assertThat(routes.toString()).doesNotContain("system_audit");

        mvc.perform(get("/api/v1/system/api-keys")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("A0403"));

        mvc.perform(get("/api/v1/system/menus/tree")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("A0403"));
        mvc.perform(get("/api/v1/system/dict-types")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("A0403"));
        mvc.perform(get("/api/v1/system/audit-logs")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("A0403"));

        JsonNode roleMenus = getJson("/api/v1/system/roles/menu-tree", tenantToken).path("data");
        assertThat(roleMenus.isArray()).isTrue();
        assertThat(roleMenus.size()).isGreaterThan(0);
        assertThat(roleMenus.toString()).doesNotContain("system_menu");
        assertThat(roleMenus.toString()).doesNotContain("system_dict");
        assertThat(roleMenus.toString()).doesNotContain("system_audit");

        String customerName = "租户客户_" + suffix();
        mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + tenantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", customerName, "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode tenantCustomers = getJson("/api/v1/crm/customers", tenantToken,
                "keyword", customerName).path("data");
        assertThat(tenantCustomers.path("total").asInt()).isEqualTo(1);

        JsonNode platformCustomers = getJson("/api/v1/crm/customers", platformToken,
                "keyword", customerName).path("data");
        assertThat(platformCustomers.path("total").asInt()).isZero();
    }

    @Test
    void rejectsDuplicateTenantCode() throws Exception {
        String code = "d" + suffix();
        Map<String, Object> body = Map.of(
                "code", code,
                "name", "重复租户",
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1);
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/system/tenants")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void resolvesPublicBrandingByDomainAndCode() throws Exception {
        String code = "b" + suffix();
        String name = "白标租户_" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", name,
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "status", 1));
        String domain = "erp-" + code + ".example.com";
        String logo = "https://cdn.example.com/" + code + ".png";
        mvc.perform(put("/api/v1/system/tenants/" + tenantId)
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", name,
                                "logoUrl", logo,
                                "themeColor", "#13a8a8",
                                "domain", domain,
                                "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(get("/api/v1/public/tenant/branding").header("Host", domain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.name").value(name))
                .andExpect(jsonPath("$.data.logoUrl").value(logo))
                .andExpect(jsonPath("$.data.themeColor").value("#13a8a8"));

        mvc.perform(get("/api/v1/public/tenant/branding").param("tenantCode", code))
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.logoUrl").value(logo));

        mvc.perform(get("/api/v1/public/tenant/branding").header("Host", "unknown.example.com"))
                .andExpect(jsonPath("$.data.code").value("default"));
    }

    @Test
    void companyScopesCustomersPerCompany() throws Exception {
        String code = "c" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "多公司租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1));
        String companyId = postForId("/api/v1/system/companies", Map.of(
                "tenantId", tenantId,
                "code", "gz",
                "name", "广州公司"));
        String otherCompanyId = postForId("/api/v1/system/companies", Map.of(
                "tenantId", tenantId,
                "code", "sh",
                "name", "上海公司"));

        String tenantToken = login(code, "admin", "Tenant@123");
        String customerName = "广州客户_" + suffix();
        mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + tenantToken)
                        .header("X-Company-Id", companyId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", customerName, "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + tenantToken)
                        .header("X-Company-Id", companyId)
                        .param("keyword", customerName))
                .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + tenantToken)
                        .header("X-Company-Id", otherCompanyId)
                        .param("keyword", customerName))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void platformCanResetTenantAdminPassword() throws Exception {
        String code = "r" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "重置密码租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Tenant@123",
                "status", 1));

        mvc.perform(post("/api/v1/system/tenants/" + tenantId + "/reset-admin-password")
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("password", "Reset@12345"))))
                .andExpect(jsonPath("$.code").value("0000"));

        String tenantToken = login(code, "admin", "Reset@12345");
        assertThat(tenantToken).isNotBlank();
    }

    @Test
    void disabledTenantTokenIsRejected() throws Exception {
        String code = "x" + suffix();
        String tenantId = postForId("/api/v1/system/tenants", Map.of(
                "code", code,
                "name", "停用租户_" + suffix(),
                "adminUsername", "admin",
                "adminPassword", "Admin@123",
                "status", 1));
        String tenantToken = login(code, "admin", "Admin@123");
        mvc.perform(put("/api/v1/system/tenants/" + tenantId)
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", code,
                                "name", "停用租户",
                                "status", 0))))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + tenantToken))
                .andExpect(jsonPath("$.code").value("8888"));
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + platformToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String tenantCode, String username, String password) throws Exception {
        Map<String, Object> body = tenantCode == null
                ? Map.of("userName", username, "password", password)
                : Map.of("userName", username, "password", password, "tenantCode", tenantCode);
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url, String token, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
