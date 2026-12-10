package com.huagong.erp.platform.hr;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EmployeeEnhancementTest {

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
    void probationEmployeeCanBeRegularizedAndKeepsHistory() throws Exception {
        String employeeId = createEmployee("PROBATION");
        mvc.perform(post("/api/v1/hr/employees/" + employeeId + "/regularize")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "表现合格"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode employee = getJson("/api/v1/hr/employees/" + employeeId).path("data");
        assertThat(employee.path("status").asText()).isEqualTo("ACTIVE");
        JsonNode changes = getJson("/api/v1/hr/employees/" + employeeId + "/changes").path("data");
        assertThat(changes.get(0).path("changeType").asText()).isEqualTo("REGULAR");
    }

    @Test
    void expiringContractCreatesNotification() throws Exception {
        String employeeId = createEmployee("ACTIVE");
        mvc.perform(post("/api/v1/hr/employees/" + employeeId + "/contracts")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "contractNo", "HT-" + suffix(),
                                "contractType", "FIXED",
                                "startDate", LocalDate.now().minusMonths(11).toString(),
                                "endDate", LocalDate.now().plusDays(10).toString(),
                                "status", "ACTIVE"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode page = getJson("/api/v1/notifications?type=EMPLOYEE_CONTRACT_EXPIRING&size=50");
        assertThat(page.path("data").path("total").asInt()).isGreaterThan(0);
    }

    @Test
    void salaryUpdateRecordsAdjustmentAndEmployeeAttachmentWorks() throws Exception {
        String employeeId = createEmployee("ACTIVE");
        String userId = postForId("/api/v1/system/users", Map.of(
                "username", "salary_" + suffix(),
                "password", "Salary@12345",
                "realName", "调薪员工",
                "status", 1));
        String configId = postForId("/api/v1/performance/salary-configs", Map.of(
                "userId", userId,
                "baseSalary", new BigDecimal("8000"),
                "socialBase", new BigDecimal("8000"),
                "socialRate", new BigDecimal("0.1"),
                "fundBase", new BigDecimal("8000"),
                "fundRate", new BigDecimal("0.07"),
                "status", 1));
        mvc.perform(put("/api/v1/performance/salary-configs/" + configId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "baseSalary", new BigDecimal("9000"),
                                "socialBase", new BigDecimal("9000"),
                                "socialRate", new BigDecimal("0.1"),
                                "fundBase", new BigDecimal("9000"),
                                "fundRate", new BigDecimal("0.07"),
                                "status", 1,
                                "remark", "年度调薪"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode adjustments = getJson("/api/v1/performance/salary-configs/" + configId
                + "/adjustments").path("data");
        assertThat(adjustments.size()).isEqualTo(1);
        assertThat(adjustments.get(0).path("afterBase").decimalValue()).isEqualByComparingTo("9000");
        assertThat(adjustments.get(0).path("reason").asText()).isEqualTo("年度调薪");

        MockMultipartFile file = new MockMultipartFile("file", "id-card.txt", "text/plain",
                "员工证件".getBytes());
        mvc.perform(multipart("/api/v1/files/attachments")
                        .file(file)
                        .param("bizType", "EMPLOYEE")
                        .param("bizId", employeeId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    @Test
    void publishesOrgVersionSnapshot() throws Exception {
        mvc.perform(post("/api/v1/system/org-versions")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "2026年组织架构"))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode versions = getJson("/api/v1/system/org-versions").path("data");
        assertThat(versions.size()).isGreaterThan(0);
        String id = versions.get(0).path("id").asText();
        JsonNode detail = getJson("/api/v1/system/org-versions/" + id).path("data");
        assertThat(detail.path("snapshot").isArray()).isTrue();
        assertThat(detail.path("snapshot").size()).isGreaterThan(0);
    }

    @Test
    void employeeLinksToOneUserAndDuplicateLinkIsRejected() throws Exception {
        String username = "link_" + suffix();
        String userId = postForId("/api/v1/system/users", Map.of(
                "username", username,
                "password", "Link@12345",
                "realName", "关联员工",
                "status", 1));
        String employeeId = postForId("/api/v1/hr/employees", Map.of(
                "employeeNo", "EMP-LINK-" + suffix(),
                "name", "关联员工",
                "status", "ACTIVE",
                "userId", userId));

        JsonNode employee = getJson("/api/v1/hr/employees/" + employeeId).path("data");
        assertThat(employee.path("userId").asText()).isEqualTo(userId);
        assertThat(employee.path("userName").asText()).isEqualTo(username);

        JsonNode user = getJson("/api/v1/system/users/" + userId).path("data");
        assertThat(user.path("employeeId").asText()).isEqualTo(employeeId);
        assertThat(user.path("employeeName").asText()).isEqualTo("关联员工");

        mvc.perform(post("/api/v1/hr/employees")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "employeeNo", "EMP-DUP-" + suffix(),
                                "name", "重复关联",
                                "status", "ACTIVE",
                                "userId", userId))))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void linkedOwnerEmployeeNameFlowsToCustomerAndContract() throws Exception {
        String employeeName = "业务员工-" + suffix();
        String employeeId = postForId("/api/v1/hr/employees", Map.of(
                "employeeNo", "EMP-OWN-" + suffix(),
                "name", employeeName,
                "status", "ACTIVE",
                "userId", "1000"));

        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "关联客户-" + suffix()));
        JsonNode customer = getJson("/api/v1/crm/customers/" + customerId).path("data");
        assertThat(customer.path("ownerName").asText()).isEqualTo(employeeName);

        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "关联合同-" + suffix(),
                "items", java.util.List.of(Map.of(
                        "productName", "测试产品",
                        "quantity", 1,
                        "unitPrice", 100))));
        JsonNode contract = getJson("/api/v1/sales/contracts/" + contractId).path("data");
        assertThat(contract.path("ownerName").asText()).isEqualTo(employeeName);
        assertThat(employeeId).isNotBlank();

        JsonNode overview = getJson("/api/v1/hr/employees/" + employeeId + "/overview").path("data");
        assertThat(overview.path("customerCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(overview.path("contractCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(overview.path("contractAmount").decimalValue()).isPositive();

        String period = LocalDate.now().toString().substring(0, 7);
        mvc.perform(post("/api/v1/performance/kpi/generate")
                        .param("period", period)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode summaries = getJson("/api/v1/performance/kpi/summaries?period=" + period).path("data");
        JsonNode summary = null;
        for (JsonNode row : summaries) {
            if (employeeId.equals(row.path("employeeId").asText())) {
                summary = row;
                break;
            }
        }
        assertThat(summary).isNotNull();
        assertThat(summary.path("coefficient").decimalValue())
                .isBetween(new BigDecimal("0.50"), new BigDecimal("1.50"));

        mvc.perform(post("/api/v1/performance/kpi/summary/" + employeeId + "/confirm")
                        .param("period", period)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/performance/kpi/summary/" + employeeId + "/lock")
                        .param("period", period)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode locked = getJson("/api/v1/performance/kpi/summary/" + employeeId
                + "?period=" + period).path("data");
        assertThat(locked.path("status").asText()).isEqualTo("LOCKED");
        assertThat(locked.path("scores").size()).isGreaterThan(0);
    }

    private String createEmployee(String status) throws Exception {
        return postForId("/api/v1/hr/employees", Map.of(
                "employeeNo", "EMP-" + suffix(),
                "name", "HR测试员工",
                "gender", "M",
                "phone", "13900001111",
                "hireDate", LocalDate.now().minusMonths(2).toString(),
                "status", status));
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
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
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
