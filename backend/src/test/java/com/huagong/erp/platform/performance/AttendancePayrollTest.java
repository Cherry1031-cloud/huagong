package com.huagong.erp.platform.performance;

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

import java.math.BigDecimal;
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
class AttendancePayrollTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String PERIOD = "2026-11";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String username;

    @BeforeEach
    void setUp() throws Exception {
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
        username = "hr_" + suffix();
    }

    @Test
    void payrollCombinesAttendanceSocialInsuranceAndTax() throws Exception {
        String userId = createUser();
        postForId("/api/v1/performance/salary-configs", Map.of(
                "userId", userId,
                "baseSalary", new BigDecimal("21750"),
                "socialBase", new BigDecimal("10000"),
                "socialRate", new BigDecimal("0.10"),
                "fundBase", new BigDecimal("10000"),
                "fundRate", new BigDecimal("0.07"),
                "status", 1));
        postForId("/api/v1/hr/attendance", Map.of(
                "userId", userId,
                "period", PERIOD,
                "standardDays", new BigDecimal("21.75"),
                "attendanceDays", new BigDecimal("20.75"),
                "absentDays", new BigDecimal("1"),
                "lateCount", 1));

        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", PERIOD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode payroll = payrollOf(userId);
        assertThat(payroll.path("attendanceDeduction").decimalValue()).isEqualByComparingTo("1000");
        assertThat(payroll.path("socialInsurance").decimalValue()).isEqualByComparingTo("1000");
        assertThat(payroll.path("housingFund").decimalValue()).isEqualByComparingTo("700");
        assertThat(payroll.path("grossAmount").decimalValue()).isEqualByComparingTo("21750");
        assertThat(payroll.path("incomeTax").decimalValue()).isEqualByComparingTo("421.5");
        assertThat(payroll.path("netAmount").decimalValue()).isEqualByComparingTo("18628.5");

        String payrollId = payroll.path("id").asText();
        mvc.perform(put("/api/v1/performance/payrolls/" + payrollId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bonusAmount", new BigDecimal("1000"),
                                "deductionAmount", BigDecimal.ZERO))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode updated = getJson("/api/v1/performance/payrolls/" + payrollId).path("data");
        assertThat(updated.path("grossAmount").decimalValue()).isEqualByComparingTo("22750");
        assertThat(updated.path("incomeTax").decimalValue()).isEqualByComparingTo("451.5");
        assertThat(updated.path("netAmount").decimalValue()).isEqualByComparingTo("19598.5");

        mvc.perform(post("/api/v1/hr/attendance")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", userId,
                                "period", PERIOD,
                                "standardDays", new BigDecimal("21.75")))))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    @Test
    void payrollWithoutAttendanceUsesFullStandardDays() throws Exception {
        String userId = createUser();
        postForId("/api/v1/performance/salary-configs", Map.of(
                "userId", userId,
                "baseSalary", new BigDecimal("10000"),
                "status", 1));
        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", PERIOD))))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode payroll = payrollOf(userId);
        assertThat(payroll.path("standardDays").decimalValue()).isEqualByComparingTo("21.75");
        assertThat(payroll.path("attendanceDeduction").decimalValue()).isEqualByComparingTo("0");
        assertThat(payroll.path("socialInsurance").decimalValue()).isEqualByComparingTo("0");
        assertThat(payroll.path("incomeTax").decimalValue()).isEqualByComparingTo("150");
        assertThat(payroll.path("netAmount").decimalValue()).isEqualByComparingTo("9850");
    }

    @Test
    void employeeSeesOnlyOwnPayslips() throws Exception {
        String userId = createUser();
        postForId("/api/v1/performance/salary-configs", Map.of(
                "userId", userId,
                "baseSalary", new BigDecimal("10000"),
                "status", 1));
        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", PERIOD))))
                .andExpect(jsonPath("$.code").value("0000"));

        String loginBody = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Passw0rd!"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String employeeToken = objectMapper.readTree(loginBody).path("data").path("token").asText();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/auth/password")
                        .header(AUTH, "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "Passw0rd!",
                                "newPassword", "Changed0rd!"))))
                .andExpect(jsonPath("$.code").value("0000"));
        String relogin = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", username, "password", "Changed0rd!"))))
                .andReturn().getResponse().getContentAsString();
        employeeToken = objectMapper.readTree(relogin).path("data").path("token").asText();

        JsonNode mine = getJsonWithToken("/api/v1/performance/payrolls/my", employeeToken).path("data");
        assertThat(mine.path("total").asInt()).isEqualTo(1);
        assertThat(mine.path("records").get(0).path("userId").asText()).isEqualTo(userId);
    }

    private String createUser() throws Exception {
        return postForId("/api/v1/system/users", Map.of(
                "username", username,
                "password", "Passw0rd!",
                "realName", "考勤员工",
                "deptId", 101,
                "postId", 202,
                "status", 1,
                "roleIds", List.of(4)));
    }

    private JsonNode payrollOf(String userId) throws Exception {
        JsonNode records = getJson("/api/v1/performance/payrolls", "period", PERIOD,
                "keyword", username, "size", "20").path("data").path("records");
        for (JsonNode record : records) {
            if (userId.equals(record.path("userId").asText())) {
                return record;
            }
        }
        throw new AssertionError("payroll not found for " + userId);
    }

    private String postForId(String url, Map<String, Object> body) throws Exception {
        String response = mvc.perform(post(url)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private JsonNode getJson(String url, String... params) throws Exception {
        var request = get(url).header(AUTH, "Bearer " + token);
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        String response = mvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private JsonNode getJsonWithToken(String url, String bearer) throws Exception {
        String response = mvc.perform(get(url).header(AUTH, "Bearer " + bearer))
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
