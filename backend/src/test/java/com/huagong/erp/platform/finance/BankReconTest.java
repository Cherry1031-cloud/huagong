package com.huagong.erp.platform.finance;

import com.alibaba.excel.EasyExcel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BankReconTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;
    private static final String DATE = "2027-07-15";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private String bankAccountId;
    private String glAccountId;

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
        String glCode = "T" + suffix();
        glAccountId = postForId("/api/v1/finance/accounts", Map.of(
                "code", glCode,
                "name", "测试银行存款",
                "category", "ASSET",
                "direction", "DEBIT",
                "status", 1));
        bankAccountId = postForId("/api/v1/finance/bank-accounts", Map.of(
                "name", "对账账户_" + suffix(),
                "accountNo", "6222" + suffix(),
                "bankName", "测试银行",
                "glAccountCode", glCode,
                "openingBalance", BigDecimal.ZERO,
                "status", 1));
    }

    @Test
    void matchesStatementToVoucherAndComputesDifference() throws Exception {
        String bank = glAccountId;
        String ar = accountId("1122");
        String voucherId = postForId("/api/v1/finance/vouchers", Map.of(
                "voucherDate", DATE,
                "remark", "客户回款",
                "entries", List.of(
                        Map.of("accountId", bank, "summary", "回款",
                                "debit", new BigDecimal("500")),
                        Map.of("accountId", ar, "summary", "回款",
                                "credit", new BigDecimal("500")))));
        mvc.perform(post("/api/v1/finance/vouchers/" + voucherId + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        String voucherCode = getJson("/api/v1/finance/vouchers/" + voucherId).path("data").path("code").asText();

        String inId = createStatement("IN", "500");
        JsonNode before = summary();
        assertThat(before.path("bookBalance").decimalValue()).isEqualByComparingTo("500");
        assertThat(before.path("statementBalance").decimalValue()).isEqualByComparingTo("500");
        assertThat(before.path("unmatchedCount").asInt()).isEqualTo(1);

        JsonNode candidates = getJson("/api/v1/finance/bank-recon/statements/" + inId + "/candidates").path("data");
        assertThat(candidates.size()).isEqualTo(1);
        assertThat(candidates.get(0).path("code").asText()).isEqualTo(voucherCode);

        mvc.perform(post("/api/v1/finance/bank-recon/statements/" + inId + "/match")
                        .header(AUTH, "Bearer " + token)
                        .param("voucherId", voucherId))
                .andExpect(jsonPath("$.code").value("0000"));
        JsonNode after = summary();
        assertThat(after.path("unmatchedCount").asInt()).isZero();

        createStatement("OUT", "100");
        JsonNode withOut = summary();
        assertThat(withOut.path("statementBalance").decimalValue()).isEqualByComparingTo("400");
        assertThat(withOut.path("bookBalance").decimalValue()).isEqualByComparingTo("500");
        assertThat(withOut.path("difference").decimalValue()).isEqualByComparingTo("100");
        assertThat(withOut.path("unmatchedCount").asInt()).isEqualTo(1);

        mvc.perform(post("/api/v1/finance/bank-recon/auto-match")
                        .header(AUTH, "Bearer " + token)
                        .param("bankAccountId", bankAccountId))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data").value(0));

        mvc.perform(post("/api/v1/finance/bank-recon/statements/" + inId + "/unmatch")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
        assertThat(summary().path("unmatchedCount").asInt()).isEqualTo(2);
    }

    @Test
    void importsBankStatementExcel() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, com.huagong.erp.platform.finance.bank.dto.BankStatementImportRow.class)
                .sheet("流水")
                .doWrite(List.of(
                        importRow("2027-07-15", "收入", "300", "客户A", "回款"),
                        importRow("2027-07-15", "支出", "100", "供应商B", "付款")));
        MockMultipartFile file = new MockMultipartFile("file", "bank.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        mvc.perform(multipart("/api/v1/finance/bank-recon/statements/import")
                        .file(file)
                        .param("bankAccountId", bankAccountId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.success").value(2));
        assertThat(summary().path("statementBalance").decimalValue()).isEqualByComparingTo("200");
    }

    @Test
    void importRejectsInvalidRows() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, com.huagong.erp.platform.finance.bank.dto.BankStatementImportRow.class)
                .sheet("流水")
                .doWrite(List.of(importRow("bad-date", "其他", "0", "客户", "错误")));
        MockMultipartFile file = new MockMultipartFile("file", "bank.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        mvc.perform(multipart("/api/v1/finance/bank-recon/statements/import")
                        .file(file)
                        .param("bankAccountId", bankAccountId)
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.errors.length()").value(3));
    }

    private com.huagong.erp.platform.finance.bank.dto.BankStatementImportRow importRow(
            String date, String direction, String amount, String counterparty, String summary) {
        var row = new com.huagong.erp.platform.finance.bank.dto.BankStatementImportRow();
        row.setTransactionDate(date);
        row.setDirection(direction);
        row.setAmount(new BigDecimal(amount));
        row.setCounterparty(counterparty);
        row.setSummary(summary);
        return row;
    }

    @Test
    void rejectsInvalidDirection() throws Exception {
        mvc.perform(post("/api/v1/finance/bank-recon/statements")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "bankAccountId", bankAccountId,
                                "transactionDate", DATE,
                                "direction", "OTHER",
                                "amount", new BigDecimal("10")))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private String createStatement(String direction, String amount) throws Exception {
        return postForId("/api/v1/finance/bank-recon/statements", Map.of(
                "bankAccountId", bankAccountId,
                "transactionDate", DATE,
                "direction", direction,
                "amount", new BigDecimal(amount),
                "counterparty", "测试往来",
                "summary", "银行流水"));
    }

    private JsonNode summary() throws Exception {
        return getJson("/api/v1/finance/bank-recon/summary", "bankAccountId", bankAccountId, "to", DATE)
                .path("data");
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
