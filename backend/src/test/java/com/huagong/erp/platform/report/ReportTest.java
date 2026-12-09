package com.huagong.erp.platform.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
class ReportTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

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
    void catalogListsSeededReportsWithParameters() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/reports/catalog")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn();

        JsonNode catalog = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data");
        JsonNode sales = null;
        for (JsonNode group : catalog) {
            for (JsonNode report : group.path("reports")) {
                if ("SALES_CONTRACT_LIST".equals(report.path("code").asText())) {
                    sales = report;
                }
            }
        }
        assertThat(sales).isNotNull();
        assertThat(sales.path("name").asText()).isEqualTo("销售合同明细");
        assertThat(sales.path("parameters").toString()).contains("startDate");
    }

    @Test
    void queryReturnsColumnsAndFiltersByTenant() throws Exception {
        String code = "RPT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        long tenantRowId = 8_800_000_000L + Math.abs(code.hashCode());
        long otherRowId = tenantRowId + 1;
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '报表测试合同', 'DRAFT', '2026-01-10', 100)
                """, tenantRowId, code);
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 2, ?, 1, '其他租户合同', 'DRAFT', '2026-01-10', 200)
                """, otherRowId, code);

        MvcResult result = mvc.perform(post("/api/v1/reports/SALES_CONTRACT_LIST/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("keyword", code),
                                "page", 1,
                                "size", 20))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn();

        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data");
        assertThat(data.path("columns")).hasSize(7);
        assertThat(data.path("rows")).hasSize(1);
        assertThat(data.path("rows").get(0).get(0).asText()).isEqualTo(code);
        assertThat(data.path("rows").get(0).get(2).asText()).isEmpty();
    }

    @Test
    void aggregateEndpointGroupsAndSumsWithoutRowCap() throws Exception {
        String code = "AGG-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '聚合合同一', 'DRAFT', '2032-01-10', 100)
                """, 8_820_000_000L + Math.abs(code.hashCode()), code + "-1");
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '聚合合同二', 'DRAFT', '2032-01-11', 200)
                """, 8_821_000_000L + Math.abs(code.hashCode()), code + "-2");

        MvcResult result = mvc.perform(post("/api/v1/reports/SALES_CONTRACT_LIST/aggregate")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("keyword", code),
                                "dimension", "status",
                                "metric", "totalAmount"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn();

        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data");
        assertThat(data.path("rows")).hasSize(1);
        assertThat(data.path("sourceTotal").asLong()).isEqualTo(2);
        assertThat(data.path("scannedRows").asLong()).isEqualTo(2);
        assertThat(data.path("rows").get(0).get(3).asText()).isEqualTo("DRAFT");
        assertThat(data.path("rows").get(0).get(5).decimalValue()).isEqualByComparingTo("300");
    }

    @Test
    void themeReportsAggregateByCustomerAndMonth() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String customerName = "汇总客户_" + suffix;
        long customerId = 8_810_000_000L + Math.abs(customerName.hashCode());
        jdbc.update("""
                INSERT INTO crm_customer (id, tenant_id, code, name, status)
                VALUES (?, 1, ?, ?, 1)
                """, customerId, "CUST-" + suffix, customerName);
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, ?, '汇总合同一', 'SIGNED', '2031-07-01', 100)
                """, customerId + 1, "SUM-" + suffix + "-1", customerId);
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, ?, '汇总合同二', 'SIGNED', '2031-07-02', 200)
                """, customerId + 2, "SUM-" + suffix + "-2", customerId);

        MvcResult customer = mvc.perform(post("/api/v1/reports/SALES_CUSTOMER_SUMMARY/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("keyword", customerName)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn();
        JsonNode customerRows = objectMapper
                .readTree(customer.getResponse().getContentAsString()).path("data").path("rows");
        assertThat(customerRows).hasSize(1);
        assertThat(customerRows.get(0).get(0).asText()).isEqualTo(customerName);
        assertThat(customerRows.get(0).get(1).asLong()).isEqualTo(2);
        assertThat(customerRows.get(0).get(2).decimalValue()).isEqualByComparingTo("300");

        MvcResult monthly = mvc.perform(post("/api/v1/reports/SALES_MONTHLY_TREND/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("startDate", "2031-07-01",
                                        "endDate", "2031-07-31")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn();
        JsonNode monthRows = objectMapper
                .readTree(monthly.getResponse().getContentAsString()).path("data").path("rows");
        assertThat(monthRows).hasSize(1);
        assertThat(monthRows.get(0).get(0).asText()).isEqualTo("2031-07");
        assertThat(monthRows.get(0).get(1).asLong()).isEqualTo(2);
        assertThat(monthRows.get(0).get(3).decimalValue()).isEqualByComparingTo("300");
    }

    @Test
    void queryRejectsUnknownParameterAndInvalidDate() throws Exception {
        mvc.perform(post("/api/v1/reports/SALES_CONTRACT_LIST/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("unknown", "1")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        mvc.perform(post("/api/v1/reports/SALES_CONTRACT_LIST/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("startDate", "not-a-date")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }

    @Test
    void unknownReportReturnsNotFound() throws Exception {
        mvc.perform(post("/api/v1/reports/NOT_EXISTS/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("params", Map.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0404"));
    }

    @Test
    void exportStreamsExcel() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/reports/PURCHASE_ORDER_LIST/export")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(result.getResponse().getContentType())
                .contains("spreadsheetml");
        assertThat(result.getResponse().getContentAsByteArray()).isNotEmpty();
    }
}
