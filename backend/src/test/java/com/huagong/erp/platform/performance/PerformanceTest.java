package com.huagong.erp.platform.performance;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendance;
import com.huagong.erp.platform.performance.attendance.mapper.HrAttendanceMapper;
import com.huagong.erp.platform.performance.commission.mapper.FinCommissionMapper;
import com.huagong.erp.platform.performance.payroll.mapper.HrPayrollMapper;
import com.huagong.erp.platform.performance.salary.mapper.HrSalaryConfigMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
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
class PerformanceTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private HrSalaryConfigMapper salaryMapper;

    @Autowired
    private HrPayrollMapper payrollMapper;

    @Autowired
    private FinCommissionMapper commissionMapper;

    @Autowired
    private HrAttendanceMapper attendanceMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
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
        salaryMapper.hardDeleteByUserId(1000L);
        attendanceMapper.delete(Wrappers.<HrAttendance>lambdaQuery()
                .eq(HrAttendance::getUserId, 1000L)
                .eq(HrAttendance::getPeriod, YearMonth.now().toString()));
        payrollMapper.hardDeleteByUserAndPeriod(1000L, YearMonth.now().toString());
        commissionMapper.hardDeleteByUserAndPeriod(1000L, YearMonth.now().toString());
    }

    @Test
    void completesContractGeneratesCommissionAndPayroll() throws Exception {
        String period = YearMonth.now().toString();
        String customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "提成客户_" + suffix(), "type", "COMPANY", "status", 1));
        String contractId = postForId("/api/v1/sales/contracts", Map.of(
                "customerId", customerId,
                "title", "提成测试合同_" + suffix(),
                "type", "PRODUCT",
                "taxRate", new BigDecimal("0"),
                "items", List.of(Map.of(
                        "productName", "产品A",
                        "quantity", new BigDecimal("10"),
                        "unitPrice", new BigDecimal("100"),
                        "taxRate", new BigDecimal("0"),
                        "costPrice", new BigDecimal("60")))));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/complete")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        String contractCode = getJson("/api/v1/sales/contracts/" + contractId)
                .path("data").path("code").asText();
        JsonNode commissions = getJson("/api/v1/performance/commissions", "keyword", contractCode);
        assertThat(commissions.path("data").path("total").asInt()).isEqualTo(1);
        JsonNode commission = commissions.path("data").path("records").get(0);
        assertThat(commission.path("grossProfit").decimalValue()).isEqualByComparingTo("400");
        assertThat(commission.path("rate").decimalValue()).isEqualByComparingTo("0.03");
        assertThat(commission.path("amount").decimalValue()).isEqualByComparingTo("12");
        assertThat(commission.path("period").asText()).isEqualTo(period);
        assertThat(commission.path("userId").asText()).isEqualTo("1000");

        JsonNode rules = getJson("/api/v1/performance/commission-rules");
        assertThat(rules.path("data").path("total").asInt()).isGreaterThanOrEqualTo(3);

        String salaryId = postForId("/api/v1/performance/salary-configs", Map.of(
                "userId", 1000, "baseSalary", new BigDecimal("5000"), "status", 1));
        mvc.perform(post("/api/v1/performance/salary-configs")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userId", 1000, "baseSalary", new BigDecimal("6000"), "status", 1))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", period))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode payrollPage = getJson("/api/v1/performance/payrolls", "period", period);
        JsonNode payroll = null;
        for (JsonNode record : payrollPage.path("data").path("records")) {
            if ("1000".equals(record.path("userId").asText())) {
                payroll = record;
            }
        }
        assertThat(payroll).isNotNull();
        assertThat(payroll.path("baseSalary").decimalValue()).isEqualByComparingTo("5000");
        assertThat(payroll.path("commissionAmount").decimalValue()).isEqualByComparingTo("12");
        assertThat(payroll.path("incomeTax").decimalValue()).isEqualByComparingTo("0.36");
        assertThat(payroll.path("netAmount").decimalValue()).isEqualByComparingTo("5011.64");
        String payrollId = payroll.path("id").asText();

        mvc.perform(put("/api/v1/performance/payrolls/" + payrollId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bonusAmount", new BigDecimal("100"),
                                "deductionAmount", new BigDecimal("50"),
                                "remark", "月度奖金"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode updated = payroll(payrollId, period);
        assertThat(updated.path("incomeTax").decimalValue()).isEqualByComparingTo("3.36");
        assertThat(updated.path("netAmount").decimalValue()).isEqualByComparingTo("5058.64");

        JsonNode detail = getJson("/api/v1/performance/payrolls/" + payrollId).path("data");
        assertThat(detail.path("period").asText()).isEqualTo(period);
        assertThat(detail.path("netAmount").decimalValue()).isEqualByComparingTo("5058.64");
        assertThat(detail.path("realName").asText()).isEqualTo("系统管理员");

        mvc.perform(post("/api/v1/performance/payrolls/" + payrollId + "/pay")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(payroll(payrollId, period).path("status").asText()).isEqualTo("PAID");

        mvc.perform(post("/api/v1/performance/payrolls/generate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("period", period))))
                .andExpect(jsonPath("$.data").value(0));
        assertThat(payroll(payrollId, period).path("netAmount").decimalValue()).isEqualByComparingTo("5058.64");

        mvc.perform(put("/api/v1/performance/payrolls/" + payrollId)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bonusAmount", new BigDecimal("0"),
                                "deductionAmount", new BigDecimal("0")))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/performance/salary-configs/" + salaryId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode payroll(String id, String period) throws Exception {
        JsonNode page = getJson("/api/v1/performance/payrolls", "period", period);
        for (JsonNode record : page.path("data").path("records")) {
            if (id.equals(record.path("id").asText())) {
                return record;
            }
        }
        throw new AssertionError("payroll not found: " + id);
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

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
