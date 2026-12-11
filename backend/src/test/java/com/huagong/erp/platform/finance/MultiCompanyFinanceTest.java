package com.huagong.erp.platform.finance;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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

/** Opening balances and profit close must be isolated per company. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MultiCompanyFinanceTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;
    private Long companyA;
    private Long companyB;

    @BeforeEach
    void setUp() throws Exception {
        token = login();
        companyA = jdbc.queryForObject("""
                SELECT id FROM sys_company WHERE tenant_id = 1 AND is_default = 1
                  AND deleted_at IS NULL LIMIT 1
                """, Long.class);
        String created = mvc.perform(post("/api/v1/system/companies")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "MC_" + suffix(), "name", "多公司乙",
                                "status", 1, "isDefault", false))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        companyB = Long.valueOf(objectMapper.readTree(created).path("data").asText());
    }

    @Test
    void openingBalancesAreSavedPerCompany() throws Exception {
        String cash = accountId("1001");
        String capital = accountId("4001");

        saveOpening(2029, companyA, cash, capital, "1000");
        saveOpening(2029, companyB, cash, capital, "2000");

        JsonNode a = opening(2029, companyA);
        JsonNode b = opening(2029, companyB);
        assertThat(a.path("totalDebit").decimalValue()).isEqualByComparingTo("1000");
        assertThat(b.path("totalDebit").decimalValue()).isEqualByComparingTo("2000");
    }

    @Test
    void profitCloseRunsForEachCompanySeparately() throws Exception {
        String cash = accountId("1002");
        String revenue = accountId("6001");

        postVoucher(companyA, cash, revenue, "1000");
        postVoucher(companyB, cash, revenue, "500");

        closeProfit(companyA);
        closeProfit(companyB);

        JsonNode aClosing = vouchers("PROFIT_CLOSE", companyA);
        JsonNode bClosing = vouchers("PROFIT_CLOSE", companyB);
        assertThat(hasCredit(aClosing, "1000")).isTrue();
        assertThat(hasCredit(bClosing, "500")).isTrue();
        assertThat(hasCredit(aClosing, "500")).isFalse();
        assertThat(hasCredit(bClosing, "1000")).isFalse();
    }

    private void saveOpening(int year, Long companyId, String debitAccount,
                             String creditAccount, String amount) throws Exception {
        mvc.perform(put("/api/v1/finance/opening-balances")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "year", year,
                                "companyId", companyId,
                                "entries", List.of(
                                        Map.of("accountId", debitAccount, "debit", new BigDecimal(amount)),
                                        Map.of("accountId", creditAccount, "credit", new BigDecimal(amount)))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode opening(int year, Long companyId) throws Exception {
        String response = mvc.perform(get("/api/v1/finance/opening-balances")
                        .param("year", String.valueOf(year))
                        .header(AUTH, "Bearer " + token)
                        .header("X-Company-Id", String.valueOf(companyId)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private void postVoucher(Long companyId, String debitAccount, String creditAccount,
                             String amount) throws Exception {
        String created = mvc.perform(post("/api/v1/finance/vouchers")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "voucherDate", "2031-01-10",
                                "companyId", companyId,
                                "remark", "多公司结转测试",
                                "entries", List.of(
                                        Map.of("accountId", debitAccount,
                                                "debit", new BigDecimal(amount)),
                                        Map.of("accountId", creditAccount,
                                                "credit", new BigDecimal(amount)))))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        String voucherId = objectMapper.readTree(created).path("data").asText();
        mvc.perform(post("/api/v1/finance/vouchers/" + voucherId + "/post")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private void closeProfit(Long companyId) throws Exception {
        mvc.perform(post("/api/v1/finance/ledger/close-profit")
                        .param("period", "2031-01")
                        .header(AUTH, "Bearer " + token)
                        .header("X-Company-Id", String.valueOf(companyId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private boolean hasCredit(JsonNode page, String amount) {
        for (JsonNode record : page.path("records")) {
            if (record.path("totalCredit").decimalValue().compareTo(new BigDecimal(amount)) == 0) {
                return true;
            }
        }
        return false;
    }

    private JsonNode vouchers(String sourceType, Long companyId) throws Exception {
        String response = mvc.perform(get("/api/v1/finance/vouchers")
                        .param("sourceType", sourceType)
                        .param("size", "10")
                        .header(AUTH, "Bearer " + token)
                        .header("X-Company-Id", String.valueOf(companyId)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private String accountId(String code) throws Exception {
        String response = mvc.perform(get("/api/v1/finance/accounts/options")
                        .header(AUTH, "Bearer " + token))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        for (JsonNode account : objectMapper.readTree(response).path("data")) {
            if (code.equals(account.path("code").asText())) {
                return account.path("id").asText();
            }
        }
        throw new AssertionError("account not found: " + code);
    }

    private String login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("token").asText();
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
