package com.huagong.erp.platform.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void returnsDashboardSummary() throws Exception {
        String login = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = objectMapper.readTree(login).path("data").path("token").asText();

        mvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.customerCount").isNumber())
                .andExpect(jsonPath("$.data.contractCount").isNumber())
                .andExpect(jsonPath("$.data.contractAmount").isNumber())
                .andExpect(jsonPath("$.data.receivableAmount").isNumber())
                .andExpect(jsonPath("$.data.overdueAmount").isNumber());

        mvc.perform(get("/api/v1/dashboard/insights")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.salesTrend.length()").value(6))
                .andExpect(jsonPath("$.data.purchaseTrend.length()").value(6))
                .andExpect(jsonPath("$.data.receivableAging.length()").value(4))
                .andExpect(jsonPath("$.data.lowStock").isArray())
                .andExpect(jsonPath("$.data.inventoryValue").isNumber())
                .andExpect(jsonPath("$.data.monthSalesAmount").isNumber())
                .andExpect(jsonPath("$.data.monthPurchaseAmount").isNumber())
                .andExpect(jsonPath("$.data.monthGrossProfit").isNumber())
                .andExpect(jsonPath("$.data.monthCommissionAmount").isNumber());
    }
}
