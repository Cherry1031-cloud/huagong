package com.huagong.erp.platform.finance;

import com.huagong.erp.platform.sales.payment.entity.SalPaymentPlan;
import com.huagong.erp.platform.sales.payment.mapper.SalPaymentPlanMapper;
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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FinancialReportTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String DATE = "2027-11-11";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SalPaymentPlanMapper paymentPlanMapper;

    private String token;
    private String customerId;
    private String customerName;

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
        customerName = "报表客户_" + suffix();
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", customerName, "status", 1));
    }

    @Test
    void incomeStatementAndBalanceSheet() throws Exception {
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "SALES",
                "invoiceType", "SPECIAL",
                "invoiceNo", "RPT-" + suffix(),
                "partnerId", customerId,
                "invoiceDate", DATE,
                "totalAmount", new BigDecimal("113"),
                "taxRate", new BigDecimal("0.13")));

        String bank = accountId("1002");
        String expense = accountId("6602");
        String voucherId = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "管理费用",
                "entries", List.of(
                        Map.of("accountId", expense, "summary", "办公费", "debit", new BigDecimal("30")),
                        Map.of("accountId", bank, "summary", "办公费", "credit", new BigDecimal("30")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + voucherId + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode income = incomeStatement();
        assertThat(income.path("revenue").decimalValue()).isEqualByComparingTo("100");
        assertThat(income.path("expense").decimalValue()).isEqualByComparingTo("30");
        assertThat(income.path("profit").decimalValue()).isEqualByComparingTo("70");

        JsonNode cash = getJson("/api/v1/finance/ledger/cash-flow",
                "from", DATE, "to", DATE).path("data");
        assertThat(cash.path("operatingNet").decimalValue()).isEqualByComparingTo("-30");
        assertThat(cash.path("net").decimalValue()).isEqualByComparingTo("-30");

        String inventory = accountId("1405");
        String payable = accountId("2202");
        String investingVoucher = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "购置设备",
                "sourceType", "INVESTING",
                "entries", List.of(
                        Map.of("accountId", inventory, "summary", "购置设备",
                                "debit", new BigDecimal("50")),
                        Map.of("accountId", bank, "summary", "购置设备",
                                "credit", new BigDecimal("50")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + investingVoucher + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String financingVoucher = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "取得借款",
                "sourceType", "FINANCING",
                "entries", List.of(
                        Map.of("accountId", bank, "summary", "取得借款",
                                "debit", new BigDecimal("200")),
                        Map.of("accountId", payable, "summary", "取得借款",
                                "credit", new BigDecimal("200")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + financingVoucher + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode split = getJson("/api/v1/finance/ledger/cash-flow",
                "from", DATE, "to", DATE).path("data");
        assertThat(split.path("operatingNet").decimalValue()).isEqualByComparingTo("-30");
        assertThat(split.path("investingNet").decimalValue()).isEqualByComparingTo("-50");
        assertThat(split.path("financingNet").decimalValue()).isEqualByComparingTo("200");
        assertThat(split.path("net").decimalValue()).isEqualByComparingTo("120");

        String equity = accountId("4001");
        String capitalVoucher = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "实收资本",
                "entries", List.of(
                        Map.of("accountId", bank, "summary", "实收资本",
                                "debit", new BigDecimal("100")),
                        Map.of("accountId", equity, "summary", "实收资本",
                                "credit", new BigDecimal("100")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + capitalVoucher + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode equityStatement = getJson("/api/v1/finance/ledger/equity-statement",
                "asOf", DATE).path("data");
        boolean found = false;
        for (JsonNode row : equityStatement.path("rows")) {
            if ("4001".equals(row.path("code").asText())) {
                assertThat(row.path("increase").decimalValue()).isEqualByComparingTo("100");
                assertThat(row.path("ending").decimalValue())
                        .isEqualByComparingTo(row.path("opening").decimalValue().add(new BigDecimal("100")));
                found = true;
            }
        }
        assertThat(found).isTrue();

        JsonNode balance = balanceSheet();
        assertThat(balance.path("totalAssets").decimalValue())
                .isEqualByComparingTo(balance.path("totalLiabilities").decimalValue()
                        .add(balance.path("totalEquity").decimalValue()));

        mvc.perform(post("/api/v1/finance/ledger/close-profit")
                        .header(AUTH, "Bearer " + token)
                        .param("period", "2027-11"))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode after = incomeStatement();
        assertThat(after.path("revenue").decimalValue()).isEqualByComparingTo("100");
        assertThat(after.path("expense").decimalValue()).isEqualByComparingTo("30");
        assertThat(after.path("profit").decimalValue()).isEqualByComparingTo("70");

        JsonNode afterBalance = balanceSheet();
        assertThat(afterBalance.path("totalAssets").decimalValue())
                .isEqualByComparingTo(afterBalance.path("totalLiabilities").decimalValue()
                        .add(afterBalance.path("totalEquity").decimalValue()));
    }

    @Test
    void arReconciliationMatchesGlAndReceivableSubledger() throws Exception {
        postForId("/api/v1/finance/invoices", Map.of(
                "direction", "SALES",
                "invoiceType", "SPECIAL",
                "invoiceNo", "AR-" + suffix(),
                "partnerId", customerId,
                "invoiceDate", DATE,
                "totalAmount", new BigDecimal("300"),
                "taxRate", new BigDecimal("0.13")));

        SalPaymentPlan plan = new SalPaymentPlan();
        plan.setSourceType("OPENING");
        plan.setCustomerId(Long.valueOf(customerId));
        plan.setSourceNo("OPENING-" + suffix());
        plan.setSeq(1);
        plan.setPlanDate(LocalDate.parse(DATE));
        plan.setAmount(new BigDecimal("500"));
        plan.setReceivedAmount(new BigDecimal("200"));
        plan.setStatus("PARTIAL");
        paymentPlanMapper.insert(plan);

        JsonNode data = getJson("/api/v1/finance/ledger/ar-reconciliation",
                "asOf", DATE).path("data");
        assertThat(data.path("asOf").asText()).isEqualTo(DATE);
        BigDecimal glBalance = data.path("glBalance").decimalValue();
        BigDecimal subledgerBalance = data.path("subledgerBalance").decimalValue();
        BigDecimal difference = data.path("difference").decimalValue();
        assertThat(difference).isEqualByComparingTo(glBalance.subtract(subledgerBalance));
        assertThat(data.path("matched").asBoolean())
                .isEqualTo(difference.abs().compareTo(new BigDecimal("0.005")) < 0);
        assertThat(subledgerBalance).isGreaterThanOrEqualTo(new BigDecimal("300"));

        JsonNode row = null;
        for (JsonNode candidate : data.path("rows")) {
            if (customerId.equals(candidate.path("customerId").asText())) {
                row = candidate;
            }
        }
        assertThat(row).isNotNull();
        assertThat(row.path("customerName").asText()).isEqualTo(customerName);
        assertThat(row.path("subledgerOutstanding").decimalValue()).isEqualByComparingTo("300");
    }

    private JsonNode incomeStatement() throws Exception {
        return getJson("/api/v1/finance/ledger/income-statement", "from", DATE, "to", DATE).path("data");
    }

    private JsonNode balanceSheet() throws Exception {
        return getJson("/api/v1/finance/ledger/balance-sheet", "asOf", DATE).path("data");
    }

    private String accountId(String code) throws Exception {
        JsonNode accounts = getJson("/api/v1/finance/accounts/options").path("data");
        for (JsonNode account : accounts) {
            if (code.equals(account.path("code").asText())) {
                return account.path("id").asText();
            }
        }
        throw new AssertionError("account not found: " + code);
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

    private JsonNode getJson(String url, String... params) throws Exception {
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
