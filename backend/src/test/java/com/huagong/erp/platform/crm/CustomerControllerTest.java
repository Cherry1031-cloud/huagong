package com.huagong.erp.platform.crm;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerControllerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        adminToken = login("admin", "Admin@123");
    }

    @Test
    void managesCustomerAndContacts() throws Exception {
        String name = "客户_" + suffix();
        String id = createCustomer(adminToken, name, "A", "PHONE");

        JsonNode detail = getJson("/api/v1/crm/customers/" + id, adminToken).path("data");
        assertThat(detail.path("code").asText()).startsWith("KH");
        assertThat(detail.path("name").asText()).isEqualTo(name);
        assertThat(detail.path("ownerName").asText()).isEqualTo("系统管理员");
        assertThat(detail.path("deptName").asText()).isEqualTo("总经办");

        JsonNode page = customerPage(name, adminToken);
        assertThat(page.path("total").asInt()).isEqualTo(1);
        assertThat(page.path("records").get(0).path("id").asText()).isEqualTo(id);

        String firstContact = createContact(adminToken, id, "张三", 1);
        String secondContact = createContact(adminToken, id, "李四", 0);

        JsonNode contacts = getJson("/api/v1/crm/customers/" + id + "/contacts", adminToken).path("data");
        assertThat(contacts.size()).isEqualTo(2);
        assertThat(contacts.get(0).path("name").asText()).isEqualTo("张三");
        assertThat(contacts.get(0).path("isPrimary").asInt()).isEqualTo(1);

        mvc.perform(put("/api/v1/crm/customers/" + id + "/contacts/" + secondContact)
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "李四", "isPrimary", 1))))
                .andExpect(jsonPath("$.code").value("0000"));

        contacts = getJson("/api/v1/crm/customers/" + id + "/contacts", adminToken).path("data");
        assertThat(contacts.get(0).path("name").asText()).isEqualTo("李四");
        assertThat(contacts.get(0).path("isPrimary").asInt()).isEqualTo(1);

        mvc.perform(delete("/api/v1/crm/customers/" + id + "/contacts/" + firstContact)
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/crm/customers/" + id + "/contacts", adminToken)
                .path("data").size()).isEqualTo(1);

        mvc.perform(put("/api/v1/crm/customers/" + id)
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name + "-改", "level", "B", "status", 1))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/crm/customers/" + id, adminToken)
                .path("data").path("name").asText()).isEqualTo(name + "-改");

        mvc.perform(delete("/api/v1/crm/customers/" + id).header(AUTH, "Bearer " + adminToken))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(customerPage(name, adminToken).path("total").asInt()).isZero();
    }

    @Test
    void exportsCustomersToExcel() throws Exception {
        mvc.perform(get("/api/v1/crm/customers/export")
                        .header(AUTH, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")));
    }

    @Test
    void appliesOwnerAndDepartmentDataScope() throws Exception {
        String prefix = "SC_" + suffix();
        String adminCustomer = prefix + "_A";
        String salesCustomer = prefix + "_B";

        createCustomer(adminToken, adminCustomer, "A", "PHONE");

        String salesToken = login("sales01", "Admin@123");
        createCustomer(salesToken, salesCustomer, "B", "WEB");

        List<String> salesVisible = customerNames(prefix, salesToken);
        assertThat(salesVisible).containsExactly(salesCustomer);

        String managerToken = login("sales_mgr", "Admin@123");
        List<String> managerVisible = customerNames(prefix, managerToken);
        assertThat(managerVisible).containsExactly(salesCustomer);

        List<String> adminVisible = customerNames(prefix, adminToken);
        assertThat(adminVisible).containsExactlyInAnyOrder(adminCustomer, salesCustomer);
    }

    private JsonNode customerPage(String keyword, String token) throws Exception {
        String response = mvc.perform(get("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + token)
                        .param("keyword", keyword))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private List<String> customerNames(String keyword, String token) throws Exception {
        JsonNode records = customerPage(keyword, token).path("records");
        List<String> names = new ArrayList<>();
        records.forEach(record -> names.add(record.path("name").asText()));
        return names;
    }

    @Test
    void mergesSourceCustomerIntoTarget() throws Exception {
        String source = createCustomer(adminToken, "待合并_" + suffix(), "B", "PHONE");
        String target = createCustomer(adminToken, "目标_" + suffix(), "A", "PHONE");
        createContact(adminToken, source, "随迁联系人", 0);

        JsonNode preview = getJson("/api/v1/crm/customers/" + source
                + "/merge-preview?targetId=" + target, adminToken).path("data");
        assertThat(preview.path("contacts").asLong()).isEqualTo(1);
        assertThat(preview.path("mergeable").asBoolean()).isTrue();

        mvc.perform(post("/api/v1/crm/customers/" + source + "/merge/" + target)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/crm/customers/" + target, adminToken)
                .path("data").path("id").asText()).isEqualTo(target);
        assertThat(getJson("/api/v1/crm/customers/" + target + "/contacts", adminToken)
                .path("data").size()).isEqualTo(1);
    }

    @Test
    void releasesClaimsAndAssignsPublicPoolCustomers() throws Exception {
        String id = createCustomer(adminToken, "公海客户_" + suffix(), "B", "PHONE");
        createContact(adminToken, id, "公海联系人", 0);

        mvc.perform(post("/api/v1/crm/customers/" + id + "/pool")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "长期未跟进"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode pool = getJson("/api/v1/crm/customers/pool?keyword=公海客户", adminToken).path("data");
        assertThat(pool.path("total").asInt()).isEqualTo(1);
        assertThat(pool.path("records").get(0).path("poolStatus").asText()).isEqualTo("POOL");

        String salesToken = login("sales01", "Admin@123");
        JsonNode salesPool = getJson("/api/v1/crm/customers/pool?keyword=公海客户", salesToken).path("data");
        assertThat(salesPool.path("total").asInt()).isEqualTo(1);

        mvc.perform(post("/api/v1/crm/customers/" + id + "/claim")
                        .header(AUTH, "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getJson("/api/v1/crm/customers/pool?keyword=公海客户", adminToken)
                .path("data").path("total").asInt()).isZero();
        assertThat(getJson("/api/v1/crm/customers/" + id, salesToken)
                .path("data").path("ownerName").asText()).isEqualTo("销售代表");

        JsonNode logs = getJson("/api/v1/crm/customers/" + id + "/pool-logs", adminToken).path("data");
        assertThat(logs.size()).isEqualTo(2);
        assertThat(logs.get(0).path("action").asText()).isEqualTo("CLAIM");
        assertThat(logs.get(1).path("action").asText()).isEqualTo("RELEASE");

        mvc.perform(post("/api/v1/crm/customers/" + id + "/recycle")
                        .header(AUTH, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "回收"))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/crm/customers/pool?keyword=公海客户", adminToken)
                .path("data").path("total").asInt()).isEqualTo(1);
    }

    @Test
    void detectsDuplicatesAndTransfersOwner() throws Exception {
        String name = "查重客户_" + suffix();
        String id = createCustomer(adminToken, name, "B", "PHONE");

        JsonNode duplicates = getJson("/api/v1/crm/customers/duplicates?name=" + name, adminToken);
        assertThat(duplicates.path("data").toString()).contains(name);

        JsonNode profile = getJson("/api/v1/auth/profile", adminToken);
        String adminId = profile.path("data").path("id").asText();
        mvc.perform(post("/api/v1/crm/customers/" + id + "/transfer")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ownerId", adminId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private String createCustomer(String token, String name, String level, String source) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/customers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "type", "COMPANY",
                                "level", level,
                                "source", source,
                                "phone", "13800009999",
                                "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String createContact(String token, String customerId, String name, int primary) throws Exception {
        String response = mvc.perform(post("/api/v1/crm/customers/" + customerId + "/contacts")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "mobile", "13900000000",
                                "isPrimary", primary))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
