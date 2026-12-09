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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomReportTest {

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
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
    }

    @Test
    void sourceMetadataIsExposed() throws Exception {
        mvc.perform(get("/api/v1/reports/custom/sources")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data[?(@.key == 'SALES_CONTRACT')]").exists())
                .andExpect(jsonPath("$.data[0].columns[0].operators").isArray())
                .andExpect(jsonPath("$.data[0].joins[?(@.key == 'RECEIVABLE')]").exists());
    }

    @Test
    void joinedSourceReturnsContractReceivableRows() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String code = "JOIN-" + suffix;
        long contractId = 8_840_000_000L + Math.abs(code.hashCode());
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '关联报表合同', 'SIGNED', '2033-01-01', 160)
                """, contractId, code);
        jdbc.update("""
                INSERT INTO sal_payment_plan (id, tenant_id, contract_id, seq, plan_date,
                    ratio, amount, received_amount, status)
                VALUES (?, 1, ?, 1, '2033-02-01', 0.5, 100, 40, 'PARTIAL')
                """, contractId + 1, contractId);
        jdbc.update("""
                INSERT INTO sal_payment_plan (id, tenant_id, contract_id, seq, plan_date,
                    ratio, amount, received_amount, status)
                VALUES (?, 1, ?, 2, '2033-03-01', 0.5, 60, 60, 'PAID')
                """, contractId + 2, contractId);

        String created = mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "合同收款关联 " + suffix,
                                "sourceKey", "SALES_CONTRACT",
                                "joinKey", "RECEIVABLE",
                                "fields", List.of("code", "totalAmount",
                                        "planAmount", "outstandingAmount"),
                                "filters", List.of(Map.of(
                                        "field", "code", "operator", "EQ", "value", code))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").asLong();

        MvcResult result = mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data");
        assertThat(data.path("columns")).hasSize(4);
        List<Double> outstanding = new ArrayList<>();
        data.path("rows").forEach(row -> outstanding.add(row.get(3).asDouble()));
        assertThat(outstanding).containsExactlyInAnyOrder(60.0, 0.0);
    }


    @Test
    void multipleJoinsReturnCombinedColumns() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String code = "MJOIN-" + suffix;
        long contractId = 8_850_000_000L + Math.abs(code.hashCode());
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '多关联合同', 'SIGNED', '2033-01-01', 160)
                """, contractId, code);
        jdbc.update("""
                INSERT INTO sal_payment_plan (id, tenant_id, contract_id, seq, plan_date,
                    ratio, amount, received_amount, status)
                VALUES (?, 1, ?, 1, '2033-02-01', 0.5, 100, 40, 'PARTIAL')
                """, contractId + 1, contractId);
        jdbc.update("""
                INSERT INTO sal_contract_item (id, tenant_id, contract_id, line_no,
                    product_name, quantity, unit_price, amount_incl_tax, amount_excl_tax)
                VALUES (?, 1, ?, 1, '多关联产品', 2, 80, 160, 160)
                """, contractId + 2, contractId);

        String created = mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "多关联报表 " + suffix,
                                "sourceKey", "SALES_CONTRACT",
                                "joinKey", "RECEIVABLE,ITEMS",
                                "fields", List.of("code", "planAmount", "itemAmount"),
                                "filters", List.of(Map.of(
                                        "field", "code", "operator", "EQ", "value", code))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").asLong();
        mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.rows[0][2]").value(160));
    }

    @Test
    void customReportLifecycleAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String code = "CUS-" + suffix;
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 1, ?, 1, '自定义报表合同', 'DRAFT', '2032-01-01', 123)
                """, 8_820_000_000L + Math.abs(code.hashCode()), code);
        jdbc.update("""
                INSERT INTO sal_contract (id, tenant_id, code, customer_id, title,
                    status, sign_date, total_amount)
                VALUES (?, 2, ?, 1, '其他租户合同', 'DRAFT', '2032-01-01', 999)
                """, 8_830_000_000L + Math.abs(code.hashCode()), code);

        String created = mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "合同筛选报表 " + suffix,
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("code", "title", "customerName", "totalAmount"),
                                "filters", List.of(Map.of(
                                        "field", "code", "operator", "CONTAINS", "value", code)),
                                "computedFields", List.of(
                                        Map.of(
                                                "key", "doubleAmount",
                                                "label", "双倍金额",
                                                "expression", "totalAmount * 2"),
                                        Map.of(
                                                "key", "quadAmount",
                                                "label", "四倍金额",
                                                "expression", "doubleAmount * 2")),
                                "shared", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).path("data").asLong();

        MvcResult result = mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data");
        assertThat(data.path("columns")).hasSize(6);
        assertThat(data.path("columns").get(4).path("key").asText()).isEqualTo("doubleAmount");
        assertThat(data.path("columns").get(5).path("key").asText()).isEqualTo("quadAmount");
        assertThat(data.path("rows").get(0).get(0).asText()).isEqualTo(code);
        assertThat(data.path("rows").get(0).get(3).decimalValue()).isEqualByComparingTo("123");
        assertThat(data.path("rows").get(0).get(4).decimalValue()).isEqualByComparingTo("246");
        assertThat(data.path("rows").get(0).get(5).decimalValue()).isEqualByComparingTo("492");

        mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "params", Map.of("code", "NO-MATCH-" + suffix)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        MvcResult exported = mvc.perform(get("/api/v1/reports/custom/" + id + "/export")
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(exported.getResponse().getContentType()).contains("spreadsheetml");
        assertThat(exported.getResponse().getContentAsByteArray()).isNotEmpty();

        mvc.perform(put("/api/v1/reports/custom/" + id)
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "合同筛选报表改 " + suffix,
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("code", "totalAmount"),
                                "filters", List.of(Map.of(
                                        "field", "code", "operator", "EQ", "value", code)),
                                "computedFields", List.of(Map.of(
                                        "key", "halfAmount",
                                        "label", "半额",
                                        "expression", "totalAmount / 2"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.columns").value(org.hamcrest.Matchers.hasSize(3)))
                .andExpect(jsonPath("$.data.rows[0][2]").value(61.5))
                .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(delete("/api/v1/reports/custom/" + id)
                        .header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"));

        mvc.perform(post("/api/v1/reports/custom/" + id + "/query")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0404"));
    }

    @Test
    void invalidFieldOrOperatorIsRejected() throws Exception {
        mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "非法字段报表",
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("code", "notAField")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "非法运算符报表",
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("totalAmount"),
                                "filters", List.of(Map.of(
                                        "field", "totalAmount", "operator", "CONTAINS",
                                        "value", "1"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "非法计算字段报表",
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("totalAmount"),
                                "computedFields", List.of(Map.of(
                                        "key", "badField",
                                        "label", "非法字段",
                                        "expression", "missingField * 2"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));

        mvc.perform(post("/api/v1/reports/custom")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "前向引用计算字段报表",
                                "sourceKey", "SALES_CONTRACT",
                                "fields", List.of("totalAmount"),
                                "computedFields", List.of(
                                        Map.of(
                                                "key", "firstField",
                                                "label", "前向引用",
                                                "expression", "laterField * 2"),
                                        Map.of(
                                                "key", "laterField",
                                                "label", "后定义字段",
                                                "expression", "totalAmount"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0400"));
    }
}
