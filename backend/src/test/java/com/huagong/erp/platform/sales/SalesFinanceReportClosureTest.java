package com.huagong.erp.platform.sales;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies sales outbound / return / ledger / report closure with real RBAC and approval engine enabled.
 */
@SpringBootTest(properties = {
        "app.approval.enabled=true",
        "app.approval.callback-token=test-callback-token"
})
@AutoConfigureMockMvc
@Transactional
class SalesFinanceReportClosureTest {

    private static final String AUTH = HttpHeaders.AUTHORIZATION;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void salesOutboundScopeOvershipmentAndLogisticsGuards() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesAId = createUserWithRole("sales_out_a", "R_SALES", 101L);
        Long salesBId = createUserWithRole("sales_out_b", "R_SALES", 101L);
        String salesAToken = loginUser(salesAId);
        String salesBToken = loginUser(salesBId);

        String customerId = createOk(salesAToken, "/api/v1/crm/customers",
                Map.of("name", "闭环客户A_" + salesAId, "status", 1));
        String productId = createOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "闭环产品_" + salesAId, "unit", "件",
                "salePrice", 100, "purchasePrice", 60, "status", 1));
        String warehouseId = createOk(adminToken, "/api/v1/inventory/warehouses",
                Map.of("code", "WH_" + salesAId, "name", "闭环仓_" + salesAId, "status", 1));
        String stockInId = createOk(adminToken, "/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", 50, "unitPrice", 60))));
        expectOk(mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm").header(AUTH, bearer(adminToken))));

        String contractId = createContract(salesAToken, customerId, productId, BigDecimal.ZERO, new BigDecimal("10"), new BigDecimal("100"));
        String contractItemId = getData(adminToken, "/api/v1/sales/contracts/" + contractId)
                .path("items").get(0).path("id").asText();

        // 1) Duplicate contractItemId lines (8 + 8 = 16 > 10) must be rejected at draft creation.
        List<Map<String, Object>> dupLines = List.of(
                Map.of("contractItemId", contractItemId, "quantity", 8),
                Map.of("contractItemId", contractItemId, "quantity", 8));
        expectConflict(mvc.perform(post("/api/v1/sales/deliveries")
                .header(AUTH, bearer(salesAToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("contractId", contractId, "warehouseId", warehouseId, "items", dupLines)))));

        // 2) Sales A can create a draft for own contract, but CANNOT confirm it (403 from missing permission).
        String draftId = createOk(salesAToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 4))));
        mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/confirm").header(AUTH, bearer(salesAToken)))
                .andExpect(jsonPath("$.code").value("A0403"));

        // 3) Logistics cannot ship before confirm; data scope isolates sales B from sales A's draft.
        mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/ship").header(AUTH, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF123"))))
                .andExpect(jsonPath("$.code").value("A0409"));
        mvc.perform(get("/api/v1/sales/deliveries/" + draftId).header(AUTH, bearer(salesBToken)))
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not("0000")));
        JsonNode bList = getData(salesBToken, "/api/v1/sales/deliveries?current=1&size=50");
        for (JsonNode node : bList.path("records")) {
            assertThat(node.path("id").asText()).isNotEqualTo(draftId);
        }

        // 4) Boss confirms outbound -> stock reduced; ship -> receive legal sequence; repeat ship rejected.
        expectOk(mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/confirm").header(AUTH, bearer(adminToken))));
        expectOk(mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/ship").header(AUTH, bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF123")))));
        expectConflict(mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/ship").header(AUTH, bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF124")))));
        expectOk(mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/receive").header(AUTH, bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("receiver", "张三")))));
        expectConflict(mvc.perform(post("/api/v1/sales/deliveries/" + draftId + "/ship").header(AUTH, bearer(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("logisticsCompany", "顺丰", "trackingNo", "SF125")))));

        // Two remaining drafts of 4 each while contract has 6 remaining: first confirms (4<=6), second must fail (4>2).
        String d1 = createOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 4))));
        String d2 = createOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 4))));
        expectOk(mvc.perform(post("/api/v1/sales/deliveries/" + d1 + "/confirm").header(AUTH, bearer(adminToken))));
        expectConflict(mvc.perform(post("/api/v1/sales/deliveries/" + d2 + "/confirm").header(AUTH, bearer(adminToken))));
    }

    @Test
    void ledgerOutboxRevenuePaidRefundAndReportIsolation() throws Exception {
        String adminToken = login("admin", "Admin@123");
        Long salesId = createUserWithRole("sales_fin_c", "R_SALES", 101L);
        String salesToken = loginUser(salesId);

        String customerId = createOk(salesToken, "/api/v1/crm/customers",
                Map.of("name", "财务闭环客户_" + salesId, "status", 1));
        String productId = createOk(adminToken, "/api/v1/inventory/products", Map.of(
                "name", "财务闭环品_" + salesId, "unit", "件",
                "salePrice", 100, "purchasePrice", 60, "status", 1));
        String warehouseId = createOk(adminToken, "/api/v1/inventory/warehouses",
                Map.of("code", "WF_" + salesId, "name", "财务闭环仓_" + salesId, "status", 1));
        String stockInId = createOk(adminToken, "/api/v1/inventory/stock-ins", Map.of(
                "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", 20, "unitPrice", 60))));
        expectOk(mvc.perform(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm").header(AUTH, bearer(adminToken))));

        BigDecimal arBaseline = accountBalance("1122");
        String contractId = createContract(salesToken, customerId, productId, new BigDecimal("0.13"), new BigDecimal("10"), new BigDecimal("100"));
        String contractItemId = getData(adminToken, "/api/v1/sales/contracts/" + contractId).path("items").get(0).path("id").asText();
        String deliveryId = createOk(adminToken, "/api/v1/sales/deliveries", Map.of(
                "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("contractItemId", contractItemId, "quantity", 10))));
        expectOk(mvc.perform(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm").header(AUTH, bearer(adminToken))));

        // 1) Outbound books AR (1122) debit 1000, revenue + VAT credit 1000.
        BigDecimal arDebitOut = jdbc.queryForObject("""
                SELECT COALESCE(SUM(e.debit), 0) FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id AND v.deleted_at IS NULL
                JOIN fin_account a ON a.id = e.account_id
                WHERE v.source_type = 'SALES_DELIVERY_REVENUE' AND v.source_id = ? AND a.code = '1122'
                """, BigDecimal.class, Long.valueOf(deliveryId));
        assertThat(arDebitOut).isEqualByComparingTo("1000");

        // 2) Invoice registration for an already delivered amount must NOT double-book revenue/AR.
        String invoiceId = createOk(adminToken, "/api/v1/finance/invoices", Map.of(
                "direction", "SALES", "invoiceType", "SPECIAL", "invoiceNo", "INV-C-" + salesId,
                "partnerId", customerId, "contractId", contractId,
                "invoiceDate", java.time.LocalDate.now().toString(),
                "totalAmount", new BigDecimal("1000"), "taxRate", new BigDecimal("0.13")));
        Integer invoiceVoucherCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE source_type = 'INVOICE' AND source_id = ? AND deleted_at IS NULL",
                Integer.class, Long.valueOf(invoiceId));
        assertThat(invoiceVoucherCount).isZero();
        assertThat(accountBalance("1122").subtract(arBaseline)).isEqualByComparingTo("1000");

        // 3) Customer pays in full -> AR account net balance becomes 0.
        JsonNode plans = getData(adminToken, "/api/v1/sales/contracts/" + contractId + "/payment-plans");
        String planId = plans.get(0).path("id").asText();
        for (JsonNode plan : plans) {
            expectOk(mvc.perform(post("/api/v1/sales/payment-plans/" + plan.path("id").asText() + "/receive")
                    .header(AUTH, bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                    .content(json(Map.of("amount", plan.path("amount").decimalValue())))));
        }
        assertThat(accountBalance("1122").subtract(arBaseline)).isEqualByComparingTo("0");

        // 4) Sales cannot confirm return; boss confirms return of 2 items after full payment -> creates sal_refund (200).
        String returnId = createOk(adminToken, "/api/v1/sales/returns", Map.of(
                "customerId", customerId, "contractId", contractId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", 2, "unitPrice", 100))));
        mvc.perform(post("/api/v1/sales/returns/" + returnId + "/confirm").header(AUTH, bearer(salesToken)))
                .andExpect(jsonPath("$.code").value("A0403"));
        expectOk(mvc.perform(post("/api/v1/sales/returns/" + returnId + "/confirm").header(AUTH, bearer(adminToken))));

        List<Map<String, Object>> refunds = jdbc.queryForList(
                "SELECT id, amount, status FROM sal_refund WHERE return_id = ? AND deleted_at IS NULL", Long.valueOf(returnId));
        assertThat(refunds).hasSize(1);
        assertThat(new BigDecimal(refunds.get(0).get("amount").toString())).isEqualByComparingTo("200");
        assertThat(refunds.get(0).get("status")).isEqualTo("PENDING");

        // Plan amount is never reduced below received amount.
        BigDecimal planAmount = jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM sal_payment_plan WHERE contract_id = ?",
                BigDecimal.class, Long.valueOf(contractId));
        assertThat(planAmount).isGreaterThanOrEqualTo(new BigDecimal("1000"));

        // Pay refund -> bank credit voucher, AR balance returns to 0 (200 credit from return reversed by 200 debit refund payout).
        String refundId = refunds.get(0).get("id").toString();
        expectOk(mvc.perform(post("/api/v1/sales/returns/refunds/" + refundId + "/pay").header(AUTH, bearer(adminToken))));
        assertThat(jdbc.queryForObject("SELECT status FROM sal_refund WHERE id = ?", String.class, Long.valueOf(refundId)))
                .isEqualTo("REFUNDED");
        assertThat(accountBalance("1122").subtract(arBaseline)).isEqualByComparingTo("0");

        // 5) Report isolation: plain sales cannot access report center, and product-price-ledger hides purchase cost.
        mvc.perform(post("/api/v1/reports/PURCHASE_ORDER_LIST/query").header(AUTH, bearer(salesToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                .andExpect(jsonPath("$.code").value("A0403"));
        mvc.perform(post("/api/v1/reports/SALES_CONTRACT_LIST/query").header(AUTH, bearer(salesToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of())))
                .andExpect(jsonPath("$.code").value("A0403"));

        JsonNode ledger = getData(salesToken, "/api/v1/reports/product-price-ledger?productId=" + productId).path("ledger");
        if (ledger.isMissingNode() || ledger.isNull()) {
            ledger = getData(salesToken, "/api/v1/reports/product-price-ledger?productId=" + productId);
        }
        for (JsonNode entry : ledger.path("entries")) {
            assertThat(entry.path("type").asText()).isNotEqualTo("PURCHASE");
        }
        assertThat(ledger.path("summary").path("purchaseAmount").decimalValue()).isEqualByComparingTo("0");
    }

    private BigDecimal accountBalance(String code) {
        List<BigDecimal> sums = jdbc.queryForList("""
                SELECT COALESCE(SUM(e.debit - e.credit), 0) FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id AND v.deleted_at IS NULL
                JOIN fin_account a ON a.id = e.account_id
                WHERE a.code = ? AND v.status = 'POSTED'
                """, BigDecimal.class, code);
        return sums.isEmpty() || sums.get(0) == null ? BigDecimal.ZERO : sums.get(0);
    }

    private String createContract(String token, String customerId, String productId, BigDecimal taxRate,
                                  BigDecimal qty, BigDecimal price) throws Exception {
        String contractId = createOk(token, "/api/v1/sales/contracts", Map.of(
                "customerId", customerId, "title", "闭环合同_" + uniqueId(), "taxRate", taxRate,
                "items", List.of(Map.of("productId", productId, "productName", "闭环产品", "unit", "件",
                        "quantity", qty, "unitPrice", price, "costPrice", 60))));
        expectOk(mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/submit").header(AUTH, bearer(token))));
        Long instanceId = jdbc.queryForObject("""
                SELECT id FROM sys_approval_instance WHERE biz_type = 'CONTRACT' AND biz_id = ? AND status = 'PENDING'
                ORDER BY id DESC LIMIT 1
                """, Long.class, Long.valueOf(contractId));
        if (instanceId != null) {
            // approve through approval service via approve endpoint
            mvc.perform(post("/api/v1/approvals/" + instanceId + "/approve")
                            .header(AUTH, bearer(adminTokenFor(token)))
                            .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("comment", "同意"))))
                    .andExpect(jsonPath("$.code").value("0000"));
        }
        String status = jdbc.queryForObject("SELECT status FROM sal_contract WHERE id = ?", String.class, Long.valueOf(contractId));
        if (!"ACTIVE".equals(status)) {
            expectOk(mvc.perform(post("/api/v1/sales/contracts/" + contractId + "/activate").header(AUTH, bearer(adminTokenFor(token)))));
        }
        return contractId;
    }

    private String adminTokenFor(String ignored) {
        return cachedAdminToken;
    }

    private String cachedAdminToken;

    @org.junit.jupiter.api.BeforeEach
    void cacheAdmin() throws Exception {
        cachedAdminToken = login("admin", "Admin@123");
    }

    private Long createUserWithRole(String prefix, String roleCode, Long deptId) {
        long id = uniqueId();
        String username = prefix + "_" + String.valueOf(id).substring(String.valueOf(id).length() - 7);
        String hash = jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = 1000", String.class);
        jdbc.update("""
                INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, dept_id, status, must_change_password)
                VALUES (?, 1, ?, ?, ?, ?, 1, 0)
                """, id, username, hash, prefix, deptId);
        Long roleId = jdbc.queryForObject("SELECT id FROM sys_role WHERE tenant_id = 1 AND code = ?", Long.class, roleCode);
        jdbc.update("INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES (1, ?, ?)", id, roleId);
        return id;
    }

    private String loginUser(Long userId) throws Exception {
        String username = jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
        return login(username, "Admin@123");
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("userName", username, "password", password))))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private String createOk(String token, String url, Object body) throws Exception {
        String resp = expectOk(mvc.perform(post(url).header(AUTH, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body))))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resp).path("data").asText();
    }

    private JsonNode getData(String token, String url) throws Exception {
        String body = mvc.perform(get(url).header(AUTH, bearer(token)))
                .andExpect(jsonPath("$.code").value("0000"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).path("data");
    }

    private ResultActions expectOk(ResultActions actions) throws Exception {
        return actions.andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"));
    }

    private void expectConflict(ResultActions actions) throws Exception {
        actions.andExpect(jsonPath("$.code").value("A0409"));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private String json(Object obj) throws Exception {
        return objectMapper.writeValueAsString(obj);
    }

    private static long uniqueId() {
        return (System.currentTimeMillis() % 1_000_000_000L) * 1_000_000L
                + ThreadLocalRandom.current().nextInt(1_000_000);
    }
}
