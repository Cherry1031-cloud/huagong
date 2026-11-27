package com.huagong.erp.platform.finance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class LedgerTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String DATE = "2027-06-15";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String customerId;
    private String supplierId;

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
        customerId = postForId("/api/v1/crm/customers", Map.of(
                "name", "总账客户_" + suffix(), "status", 1));
        supplierId = postForId("/api/v1/purchase/suppliers", Map.of(
                "name", "总账供应商_" + suffix(), "status", 1));
    }

    @Test
    void invoicesGenerateVouchersAndTrialBalance() throws Exception {
        createInvoice("SALES", customerId, "113");
        JsonNode sales = trialBalance();
        assertThat(row(sales, "1122").path("debitTotal").decimalValue()).isEqualByComparingTo("113");
        assertThat(row(sales, "6001").path("creditTotal").decimalValue()).isEqualByComparingTo("100");
        assertThat(row(sales, "2221").path("creditTotal").decimalValue()).isEqualByComparingTo("13");
        assertThat(sales.path("totalDebit").decimalValue())
                .isEqualByComparingTo(sales.path("totalCredit").decimalValue());

        createInvoice("PURCHASE", supplierId, "113");
        JsonNode both = trialBalance();
        assertThat(row(both, "1405").path("debitTotal").decimalValue()).isEqualByComparingTo("100");
        assertThat(row(both, "2202").path("creditTotal").decimalValue()).isEqualByComparingTo("113");
        assertThat(row(both, "2221").path("debitTotal").decimalValue()).isEqualByComparingTo("13");
        assertThat(both.path("totalDebit").decimalValue())
                .isEqualByComparingTo(both.path("totalCredit").decimalValue());
    }

    @Test
    void manualVoucherMustBalanceBeforePosting() throws Exception {
        String cash = accountId("1001");
        String capital = accountId("4001");
        mvc.perform(post("/api/v1/finance/vouchers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "voucherDate", DATE,
                                "entries", List.of(
                                        Map.of("accountId", cash, "summary", "投资款",
                                                "debit", new BigDecimal("500")),
                                        Map.of("accountId", capital, "summary", "投资款",
                                                "credit", new BigDecimal("400")))))))
                .andExpect(jsonPath("$.code").value("A0400"));

        String voucherId = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "收到投资款",
                "entries", List.of(
                        Map.of("accountId", cash, "summary", "投资款",
                                "debit", new BigDecimal("500")),
                        Map.of("accountId", capital, "summary", "投资款",
                                "credit", new BigDecimal("500")))));
        JsonNode draft = getJson("/api/v1/finance/vouchers/" + voucherId).path("data");
        assertThat(draft.path("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.path("code").asText()).startsWith("PZ");
        assertThat(draft.path("entries").size()).isEqualTo(2);

        mvc.perform(post("/api/v1/finance/vouchers/" + voucherId + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode posted = getJson("/api/v1/finance/vouchers/" + voucherId).path("data");
        assertThat(posted.path("status").asText()).isEqualTo("POSTED");

        JsonNode trial = trialBalance();
        assertThat(row(trial, "1001").path("debitTotal").decimalValue()).isEqualByComparingTo("500");
        assertThat(row(trial, "4001").path("creditTotal").decimalValue()).isEqualByComparingTo("500");
    }

    @Test
    void voidingInvoiceCreatesReversalVoucher() throws Exception {
        String invoiceId = createInvoice("SALES", customerId, "113");
        mvc.perform(post("/api/v1/finance/invoices/" + invoiceId + "/void")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode vouchers = getJson("/api/v1/finance/vouchers", "period", "2027-06", "size", "50")
                .path("data").path("records");
        boolean reversed = false;
        for (JsonNode voucher : vouchers) {
            if ("INVOICE_VOID".equals(voucher.path("sourceType").asText())) {
                reversed = true;
            }
        }
        assertThat(reversed).isTrue();
        JsonNode trial = trialBalance();
        assertThat(row(trial, "1122").path("balance").decimalValue()).isEqualByComparingTo("0");
        assertThat(row(trial, "6001").path("balance").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void closesProfitAndLossIntoRetainedEarnings() throws Exception {
        createInvoice("SALES", customerId, "113");
        String bank = accountId("1002");
        String expense = accountId("6602");
        String voucherId = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "管理费用",
                "entries", List.of(
                        Map.of("accountId", expense, "summary", "办公费",
                                "debit", new BigDecimal("30")),
                        Map.of("accountId", bank, "summary", "办公费",
                                "credit", new BigDecimal("30")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + voucherId + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/finance/ledger/close-profit")
                        .header(AUTH, "Bearer " + token)
                        .param("period", "2027-06"))
                .andExpect(jsonPath("$.code").value("0000"));

        JsonNode trial = trialBalance();
        assertThat(row(trial, "6001").path("balance").decimalValue()).isEqualByComparingTo("0");
        assertThat(row(trial, "6602").path("balance").decimalValue()).isEqualByComparingTo("0");
        assertThat(row(trial, "4103").path("balance").decimalValue()).isEqualByComparingTo("-70");
        assertThat(trial.path("totalDebit").decimalValue())
                .isEqualByComparingTo(trial.path("totalCredit").decimalValue());

        mvc.perform(post("/api/v1/finance/ledger/close-profit")
                        .header(AUTH, "Bearer " + token)
                        .param("period", "2027-06"))
                .andExpect(jsonPath("$.code").value("A0409"));
    }

    private JsonNode trialBalance() throws Exception {
        return getJson("/api/v1/finance/ledger/trial-balance", "from", DATE, "to", "2027-06-30").path("data");
    }

    private JsonNode row(JsonNode trial, String code) {
        for (JsonNode row : trial.path("rows")) {
            if (code.equals(row.path("code").asText())) {
                return row;
            }
        }
        throw new AssertionError("account not found in trial balance: " + code);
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

    private String createInvoice(String direction, String partnerId, String total) throws Exception {
        return postForId("/api/v1/finance/invoices", Map.of(
                "direction", direction,
                "invoiceType", "SPECIAL",
                "invoiceNo", "INV-" + direction + "-" + suffix(),
                "partnerId", partnerId,
                "invoiceDate", DATE,
                "totalAmount", new BigDecimal(total),
                "taxRate", new BigDecimal("0.13")));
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
