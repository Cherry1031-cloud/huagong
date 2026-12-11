package com.huagong.erp.platform.finance;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.platform.approval.entity.SysApprovalFlow;
import com.huagong.erp.platform.approval.entity.SysApprovalFlowStep;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowMapper;
import com.huagong.erp.platform.approval.mapper.SysApprovalFlowStepMapper;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.approval.enabled=true")
@AutoConfigureMockMvc
@Transactional
class ExpenseTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SysApprovalFlowMapper flowMapper;

    @Autowired
    private SysApprovalFlowStepMapper flowStepMapper;

    private String token;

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
        flowMapper.delete(Wrappers.<SysApprovalFlow>lambdaQuery());
        flowStepMapper.delete(Wrappers.<SysApprovalFlowStep>lambdaQuery());
        createFlow();
    }

    @Test
    void expenseRequiresApprovalBeforePayment() throws Exception {
        String expenseId = createExpense();
        JsonNode draft = getJson("/api/v1/finance/expenses/" + expenseId).path("data");
        assertThat(draft.path("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.path("totalAmount").decimalValue()).isEqualByComparingTo("150");

        postExpect("/api/v1/finance/expenses/" + expenseId + "/submit", "0000");
        JsonNode submitted = getJson("/api/v1/finance/expenses/" + expenseId).path("data");
        assertThat(submitted.path("status").asText()).isEqualTo("SUBMITTED");

        String code = submitted.path("code").asText();
        assertThat(code).startsWith("BX");
        JsonNode instance = getJson("/api/v1/approvals", "keyword", code)
                .path("data").path("records").get(0);
        assertThat(instance.path("bizType").asText()).isEqualTo("EXPENSE_REIMBURSEMENT");
        assertThat(instance.path("amount").decimalValue()).isEqualByComparingTo("150");

        mvc.perform(post("/api/v1/approvals/" + instance.path("id").asText() + "/approve")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意报销"))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("status").asText()).isEqualTo("APPROVED");

        postExpect("/api/v1/finance/expenses/" + expenseId + "/pay", "0000");
        JsonNode paid = getJson("/api/v1/finance/expenses/" + expenseId).path("data");
        assertThat(paid.path("status").asText()).isEqualTo("PAID");
        assertThat(paid.path("paidAt").isNull()).isFalse();
    }

    @Test
    void approvedExpenseCreatesPayableAndPaymentClearsIt() throws Exception {
        String expenseId = createExpense();
        postExpect("/api/v1/finance/expenses/" + expenseId + "/submit", "0000");
        String code = getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("code").asText();
        JsonNode instance = getJson("/api/v1/approvals", "keyword", code)
                .path("data").path("records").get(0);
        mvc.perform(post("/api/v1/approvals/" + instance.path("id").asText() + "/approve")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "同意"))))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode payables = getJson("/api/v1/finance/payables", "keyword", code).path("data");
        assertThat(payables.path("total").asInt()).isEqualTo(1);
        JsonNode payable = payables.path("records").get(0);
        assertThat(payable.path("sourceType").asText()).isEqualTo("EXPENSE");
        assertThat(payable.path("totalAmount").decimalValue()).isEqualByComparingTo("150");

        // Expense payables are settled from the expense page only.
        mvc.perform(post("/api/v1/finance/payables/" + payable.path("id").asText() + "/payments")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", new BigDecimal("150"),
                                "method", "BANK",
                                "remark", "报销付款"))))
                .andExpect(jsonPath("$.code").value("A0409"));

        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/pay")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        assertThat(getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("status").asText()).isEqualTo("PAID");
        JsonNode after = getJson("/api/v1/finance/payables", "keyword", code).path("data");
        assertThat(after.path("records").get(0).path("status").asText()).isEqualTo("PAID");

        // A second payment attempt must not create a second payment record.
        mvc.perform(post("/api/v1/finance/expenses/" + expenseId + "/pay")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("A0409"));
        JsonNode records = getJson("/api/v1/finance/payables/" + payable.path("id").asText()
                + "/payments");
        assertThat(records.path("data").size()).isEqualTo(1);
    }

    @Test
    void rejectedExpenseCannotBePaidButCanResubmit() throws Exception {
        String expenseId = createExpense();
        postExpect("/api/v1/finance/expenses/" + expenseId + "/submit", "0000");
        String code = getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("code").asText();
        JsonNode instance = getJson("/api/v1/approvals", "keyword", code)
                .path("data").path("records").get(0);
        mvc.perform(post("/api/v1/approvals/" + instance.path("id").asText() + "/reject")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("comment", "票据不全"))))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("status").asText()).isEqualTo("REJECTED");
        postExpect("/api/v1/finance/expenses/" + expenseId + "/pay", "A0409");
        postExpect("/api/v1/finance/expenses/" + expenseId + "/submit", "0000");
        assertThat(getJson("/api/v1/finance/expenses/" + expenseId)
                .path("data").path("status").asText()).isEqualTo("SUBMITTED");
    }

    private String createExpense() throws Exception {
        String response = mvc.perform(post("/api/v1/finance/expenses")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "差旅报销_" + suffix(),
                                "expenseDate", "2026-11-27",
                                "payee", "系统管理员",
                                "items", List.of(
                                        Map.of(
                                                "expenseDate", "2026-11-20",
                                                "category", "TRAVEL",
                                                "amount", new BigDecimal("100"),
                                                "remark", "高铁"),
                                        Map.of(
                                                "expenseDate", "2026-11-21",
                                                "category", "MEAL",
                                                "amount", new BigDecimal("50"),
                                                "remark", "餐费"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").asText();
    }

    private void createFlow() throws Exception {
        mvc.perform(post("/api/v1/approval-flows")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bizType", "EXPENSE_REIMBURSEMENT",
                                "name", "费用报销审批_" + suffix(),
                                "minAmount", 0,
                                "enabled", 1,
                                "steps", List.of(Map.of("roleCode", "R_ADMIN"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private void postExpect(String url, String code) throws Exception {
        mvc.perform(post(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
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
