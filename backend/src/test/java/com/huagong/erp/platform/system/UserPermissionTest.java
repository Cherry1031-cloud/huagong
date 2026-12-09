package com.huagong.erp.platform.system;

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

import java.util.List;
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
class UserPermissionTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        adminToken = login("admin");
    }

    @Test
    void userDenyOverridesRolePermission() throws Exception {
        String salesId = objectMapper.readTree(mvc.perform(get("/api/v1/system/users")
                        .param("keyword", "sales01")
                        .header(AUTH, "Bearer " + adminToken))
                .andReturn().getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asText();

        JsonNode catalog = getJson("/api/v1/system/users/permission-catalog", adminToken).path("data");
        assertThat(catalog.toString()).contains("crm:customer:query");

        mvc.perform(put("/api/v1/system/users/" + salesId + "/permissions")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "denies", List.of("crm:customer:query")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode view = getJson("/api/v1/system/users/" + salesId + "/permissions", adminToken).path("data");
        assertThat(view.path("denies").toString()).contains("crm:customer:query");
        assertThat(view.path("effective").toString())
                .as("effective=" + view.path("effective") + " denies=" + view.path("denies"))
                .doesNotContain("crm:customer:query");

        String salesToken = login("sales01");
        mvc.perform(get("/api/v1/crm/customers").header(AUTH, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0403"));
    }

    @Test
    void fieldPermissionRulesHideAndRevealCustomerPhone() throws Exception {
        String salesToken = login("sales01");
        String customerId = createCustomer(salesToken);

        mvc.perform(post("/api/v1/system/field-permissions")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "CUSTOMER",
                                "fieldKey", "phone",
                                "roleId", 4,
                                "mode", "HIDE"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode rules = getJson("/api/v1/system/field-permissions?bizType=CUSTOMER", adminToken).path("data");
        assertThat(rules.toString()).contains("phone");
        JsonNode hidden = getJson("/api/v1/crm/customers/" + customerId, salesToken).path("data");
        assertThat(hidden.has("phone")).isFalse();

        String salesId = userId(salesToken);
        mvc.perform(post("/api/v1/system/field-permissions")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "CUSTOMER",
                                "fieldKey", "phone",
                                "userId", salesId,
                                "mode", "VISIBLE"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode visible = getJson("/api/v1/crm/customers/" + customerId, salesToken).path("data");
        assertThat(visible.path("phone").asText()).isEqualTo("13800009999");
    }

    @Test
    void masksContactSensitiveFieldsWithoutPermission() throws Exception {
        String managerToken = login("sales_mgr");
        String managerId = userId(managerToken);
        String customerId = createCustomer(login("sales01"));
        mvc.perform(post("/api/v1/crm/customers/" + customerId + "/contacts")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "敏感联系人",
                                "mobile", "13912345678",
                                "email", "person@example.com",
                                "isPrimary", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(put("/api/v1/system/users/" + managerId + "/permissions")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "denies", List.of("crm:contact:sensitive")))))
                .andExpect(jsonPath("$.code").value("0000"));

        String managerToken2 = login("sales_mgr");
        JsonNode contacts = getJson("/api/v1/crm/customers/" + customerId + "/contacts", managerToken2)
                .path("data");
        assertThat(contacts.get(0).path("mobile").asText()).isEqualTo("139****5678");
        assertThat(contacts.get(0).path("email").asText()).isEqualTo("p***@example.com");
    }

    private String userId(String token) throws Exception {
        return objectMapper.readTree(mvc.perform(get("/api/v1/auth/profile")
                        .header(AUTH, "Bearer " + token))
                .andReturn().getResponse().getContentAsString()).path("data").path("id").asText();
    }

    private String createCustomer(String token) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "脱敏客户_" + UUID.randomUUID().toString().substring(0, 8),
                                "phone", "13800009999",
                                "email", "customer@example.com",
                                "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String username) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }
}
