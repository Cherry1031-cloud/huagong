package com.huagong.erp.platform.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ExportTest {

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
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void exportsBusinessListsAsExcel() throws Exception {
        List<String> urls = List.of(
                "/api/v1/purchase/suppliers/export",
                "/api/v1/purchase/orders/export",
                "/api/v1/inventory/stock-ins/export",
                "/api/v1/inventory/stock-outs/export",
                "/api/v1/inventory/transfers/export",
                "/api/v1/inventory/stocktakes/export",
                "/api/v1/inventory/stocks/export",
                "/api/v1/finance/receivables/export",
                "/api/v1/finance/payables/export",
                "/api/v1/performance/commissions/export",
                "/api/v1/performance/payrolls/export");
        for (String url : urls) {
            byte[] content = mvc.perform(get(url)
                            .header(AUTH, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", containsString("spreadsheetml")))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray();
            if (content.length < 1000) {
                throw new AssertionError("export too small for " + url + ": " + content.length);
            }
        }
    }
}
