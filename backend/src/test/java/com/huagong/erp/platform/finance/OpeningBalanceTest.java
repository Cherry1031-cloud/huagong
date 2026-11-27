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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpeningBalanceTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void savesBalancedOpeningAndIncludesInBalanceSheet() throws Exception {
        String cash = accountId("1001");
        String capital = accountId("4001");
        JsonNode before = balanceSheet();
        BigDecimal beforeAssets = before.path("totalAssets").decimalValue();
        BigDecimal beforeEquity = before.path("totalEquity").decimalValue();

        save(yearBody(2027, List.of(
                Map.of("accountId", cash, "debit", new BigDecimal("1000")),
                Map.of("accountId", capital, "credit", new BigDecimal("1000")))));

        JsonNode opening = getJson("/api/v1/finance/opening-balances", "year", "2027").path("data");
        assertThat(opening.path("totalDebit").decimalValue()).isEqualByComparingTo("1000");
        assertThat(opening.path("totalCredit").decimalValue()).isEqualByComparingTo("1000");
        assertThat(row(opening, "1001").path("debit").decimalValue()).isEqualByComparingTo("1000");

        JsonNode after = balanceSheet();
        assertThat(after.path("totalAssets").decimalValue())
                .isEqualByComparingTo(beforeAssets.add(new BigDecimal("1000")));
        assertThat(after.path("totalEquity").decimalValue())
                .isEqualByComparingTo(beforeEquity.add(new BigDecimal("1000")));
        assertThat(after.path("totalAssets").decimalValue())
                .isEqualByComparingTo(after.path("totalLiabilities").decimalValue()
                        .add(after.path("totalEquity").decimalValue()));

        save(yearBody(2027, List.of(
                Map.of("accountId", cash, "debit", new BigDecimal("1000")),
                Map.of("accountId", capital, "credit", new BigDecimal("1000")))));
        JsonNode again = balanceSheet();
        assertThat(again.path("totalAssets").decimalValue())
                .isEqualByComparingTo(after.path("totalAssets").decimalValue());
    }

    @Test
    void rejectsUnbalancedOpening() throws Exception {
        mvc.perform(put("/api/v1/finance/opening-balances")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(yearBody(2027, List.of(
                                Map.of("accountId", accountId("1001"), "debit", new BigDecimal("100")),
                                Map.of("accountId", accountId("4001"), "credit", new BigDecimal("50")))))))
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    private Map<String, Object> yearBody(int year, List<Map<String, Object>> entries) {
        return Map.of("year", year, "entries", entries);
    }

    private void save(Map<String, Object> body) throws Exception {
        mvc.perform(put("/api/v1/finance/opening-balances")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(jsonPath("$.code").value("0000"));
    }

    private JsonNode balanceSheet() throws Exception {
        return getJson("/api/v1/finance/ledger/balance-sheet", "asOf", "2027-12-31").path("data");
    }

    private JsonNode row(JsonNode view, String code) {
        for (JsonNode row : view.path("rows")) {
            if (code.equals(row.path("code").asText())) {
                return row;
            }
        }
        throw new AssertionError("account not found: " + code);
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
}
