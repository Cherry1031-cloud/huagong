package com.huagong.erp.finance;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class FinanceApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7701L;
    private static final long OTHER_TENANT = 7702L;
    private static final long SCHEMA_TENANT = 7711L;
    private static final long USER = 9701L;
    private static final long PHASE10_TENANT = 7721L;
    private static final long PHASE10_USER = 9721L;

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0")
            .withDatabaseName("control")
            .withUsername("tenant_test")
            .withPassword("tenant_test")
            .withCommand("--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_0900_ai_ci");

    static String jdbcUrl(String database) {
        return "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/" + database
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                + "&allowPublicKeyRetrieval=true&useSSL=false";
    }

    @BeforeAll
    static void prepare() throws Exception {
        String sql = "GRANT ALL PRIVILEGES ON *.* TO 'tenant_test'@'%' "
                + "WITH GRANT OPTION; FLUSH PRIVILEGES;";
        var result = MYSQL.execInContainer(
                "mysql", "-uroot", "-p" + MYSQL.getPassword(), "-e", sql);
        if (result.getExitCode() != 0) {
            result = MYSQL.execInContainer("mysql", "-uroot", "-e", sql);
        }
        if (result.getExitCode() != 0) {
            throw new IllegalStateException("cannot grant: " + result.getStderr());
        }
        Flyway.configure()
                .dataSource(jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("service.tenant.service-name", () -> "finance");
        registry.add("service.tenant.shared-url", () -> jdbcUrl("control"));
        registry.add("service.tenant.shared-username", MYSQL::getUsername);
        registry.add("service.tenant.shared-password", MYSQL::getPassword);
        registry.add("service.tenant.url-template", () -> jdbcUrl("%s"));
        registry.add("service.tenant.username", MYSQL::getUsername);
        registry.add("service.tenant.password", MYSQL::getPassword);
        registry.add("service.migration.enabled", () -> "true");
        registry.add("service.migration.apply-enabled", () -> "true");
        registry.add("service.outbox.relay-delay-ms", () -> "3600000");
        registry.add("service.internal-token", () -> TOKEN);
        registry.add("finance.invoice-verify.mode", () -> "STUB_VERIFIED");
        registry.add("SERVICE_NODE_ID", () -> "1");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.sql.init.mode", () -> "never");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void ledgerReceivablePayableInvoiceAndExpense() throws Exception {
        JsonNode accounts = data(auth(get("/api/v1/finance/accounts")));
        assertThat(accounts.size()).isEqualTo(14);
        String cashId = accountId(accounts, "1001");
        String revenueId = accountId(accounts, "6001");

        String voucherId = data(auth(post("/api/v1/finance/vouchers"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "voucherDate", "2026-12-06",
                        "remark", "测试凭证",
                        "entries", List.of(
                                Map.of("accountId", cashId, "debit", 100),
                                Map.of("accountId", revenueId, "credit", 100)))))).asText();
        data(auth(post("/api/v1/finance/vouchers/" + voucherId + "/post")));
        JsonNode trial = data(auth(get("/api/v1/finance/trial-balance")
                .param("period", "2026-12")));
        JsonNode cashLine = findRow(trial, "1001");
        assertDecimal(cashLine.path("debit"), "100");
        assertDecimal(cashLine.path("balance"), "100");

        JsonNode unbalanced = raw(auth(post("/api/v1/finance/vouchers"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "voucherDate", "2026-12-06",
                        "entries", List.of(
                                Map.of("accountId", cashId, "debit", 100),
                                Map.of("accountId", revenueId, "credit", 90))))));
        assertThat(unbalanced.path("code").asText()).isEqualTo("A0400");

        data(auth(post("/api/v1/finance/periods/2026-12/close")));
        JsonNode closed = raw(auth(post("/api/v1/finance/vouchers"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "voucherDate", "2026-12-07",
                        "entries", List.of(
                                Map.of("accountId", cashId, "debit", 1),
                                Map.of("accountId", revenueId, "credit", 1))))));
        assertThat(closed.path("code").asText()).isEqualTo("A0409");
        data(auth(post("/api/v1/finance/periods/2026-12/reopen")));

        String receivableId = data(auth(post("/api/v1/finance/receivables"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("customerId", 5001, "totalAmount", 1000,
                        "dueDate", "2026-12-31", "sourceNo", "HT-1")))).asText();
        data(auth(post("/api/v1/finance/receivables/" + receivableId + "/receipts"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("amount", 400, "method", "BANK"))));
        JsonNode partial = data(auth(get("/api/v1/finance/receivables"))
                .param("keyword", "HT-1"));
        assertThat(partial.path("records").get(0).path("status").asText()).isEqualTo("PARTIAL");
        data(auth(post("/api/v1/finance/receivables/" + receivableId + "/receipts"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("amount", 600, "method", "BANK"))));
        JsonNode paid = data(auth(get("/api/v1/finance/receivables"))
                .param("keyword", "HT-1"));
        assertThat(paid.path("records").get(0).path("status").asText()).isEqualTo("PAID");

        String payableId = data(auth(post("/api/v1/finance/payables"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("purchaseOrderId", 8001, "orderCode", "CG-1",
                        "supplierId", 6001, "totalAmount", 500)))).asText();
        data(auth(post("/api/v1/finance/payables/" + payableId + "/payments"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("amount", 500, "method", "BANK"))));
        JsonNode payable = data(auth(get("/api/v1/finance/payables"))
                .param("keyword", "CG-1"));
        assertThat(payable.path("records").get(0).path("status").asText()).isEqualTo("PAID");

        data(auth(post("/api/v1/finance/invoices"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("direction", "OUT", "invoiceNo", "INV-1",
                        "partnerId", 5001, "partnerName", "客户A", "totalAmount", 1000))));
        JsonNode invoices = data(auth(get("/api/v1/finance/invoices")));
        assertThat(invoices.path("total").asLong()).isEqualTo(1);

        String expenseId = data(auth(post("/api/v1/finance/expenses"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("title", "差旅报销", "expenseDate", "2026-12-06",
                        "items", List.of(Map.of("amount", 120, "category", "TRAVEL"))))))
                .asText();
        data(auth(post("/api/v1/finance/expenses/" + expenseId + "/submit")));
        data(auth(post("/api/v1/finance/expenses/" + expenseId + "/approve")));
        data(auth(post("/api/v1/finance/expenses/" + expenseId + "/pay")));
        JsonNode expense = data(auth(get("/api/v1/finance/expenses/" + expenseId)));
        assertThat(expense.path("status").asText()).isEqualTo("PAID");
        assertDecimal(expense.path("totalAmount"), "120");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM finance_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("voucher.posted", "period.closed",
                "receivable.receipted", "payable.paid", "expense.paid");

        JsonNode other = data(auth(get("/api/v1/finance/vouchers"),
                OTHER_TENANT, "SHARED", 9702L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void prepaymentRefundAndInvoiceVerification() throws Exception {
        String prepaymentId = data(auth(post("/api/v1/finance/prepayments")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("direction", "IN", "partnerId", 5001,
                        "partnerName", "客户P10", "totalAmount", 500))),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).asText();
        data(auth(post("/api/v1/finance/prepayments/" + prepaymentId + "/usages")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("amount", 200, "bizType", "SALES_ORDER",
                        "bizId", 9001, "remark", "订单核销"))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        JsonNode overuse = raw(auth(post("/api/v1/finance/prepayments/"
                + prepaymentId + "/usages"), PHASE10_TENANT, "SHARED", PHASE10_USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("amount", 400, "bizType", "SALES_ORDER"))));
        assertThat(overuse.path("code").asText()).isEqualTo("A0409");

        JsonNode prepayment = byId(data(auth(get("/api/v1/finance/prepayments"),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).path("records"), prepaymentId);
        assertDecimal(prepayment.path("usedAmount"), "200");
        assertDecimal(prepayment.path("balance"), "300");
        assertThat(prepayment.path("status").asText()).isEqualTo("PARTIAL");

        String refundId = data(auth(post("/api/v1/finance/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("sourceType", "RECEIVABLE", "partnerId", 5001,
                        "partnerName", "客户P10", "amount", 100,
                        "reason", "客户退货"))),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).asText();
        data(auth(post("/api/v1/finance/refunds/" + refundId + "/approve"),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        data(auth(post("/api/v1/finance/refunds/" + refundId + "/pay"),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        JsonNode refund = byId(data(auth(get("/api/v1/finance/refunds"),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).path("records"), refundId);
        assertThat(refund.path("status").asText()).isEqualTo("PAID");

        String rejectedId = data(auth(post("/api/v1/finance/refunds")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("sourceType", "RECEIVABLE", "partnerId", 5001,
                        "partnerName", "客户P10", "amount", 50,
                        "reason", "重复退款"))),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).asText();
        data(auth(post("/api/v1/finance/refunds/" + rejectedId + "/reject"),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        JsonNode payRejected = raw(auth(post("/api/v1/finance/refunds/" + rejectedId + "/pay"),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        assertThat(payRejected.path("code").asText()).isEqualTo("A0409");

        String invoiceId = data(auth(post("/api/v1/finance/invoices")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("direction", "OUT", "invoiceNo", "INV-P10",
                        "partnerId", 5001, "partnerName", "客户P10",
                        "totalAmount", 1000))),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).asText();
        JsonNode verification = data(auth(post("/api/v1/finance/invoices/"
                + invoiceId + "/verify"), PHASE10_TENANT, "SHARED", PHASE10_USER));
        assertThat(verification.path("verifyStatus").asText()).isEqualTo("VERIFIED");
        assertThat(verification.path("verifyRef").asText()).isEqualTo("STUB-INV-P10");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM finance_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, PHASE10_TENANT);
        assertThat(events).contains("prepayment.created", "prepayment.used",
                "refund.created", "refund.approved", "refund.paid",
                "refund.rejected", "invoice.verified");
        String storedStatus = shared.queryForObject(
                "SELECT verify_status FROM fin_invoice WHERE tenant_id = ? AND id = ?",
                String.class, PHASE10_TENANT, Long.parseLong(invoiceId));
        assertThat(storedStatus).isEqualTo("VERIFIED");
        Integer refundVouchers = shared.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ?"
                        + " AND source_type = 'REFUND' AND status = 'POSTED'"
                        + " AND deleted_at IS NULL",
                Integer.class, PHASE10_TENANT);
        assertThat(refundVouchers).isEqualTo(1);

        JsonNode otherTenant = data(auth(get("/api/v1/finance/prepayments"),
                TENANT, "SHARED", USER));
        assertThat(otherTenant.path("total").asLong()).isZero();
        JsonNode otherRefunds = data(auth(get("/api/v1/finance/refunds"),
                TENANT, "SHARED", USER));
        assertThat(otherRefunds.path("total").asLong()).isZero();
    }

    @Test
    void estimatedPayableOffsetsAndCloses() throws Exception {
        String estimatedId = data(auth(post("/api/v1/finance/estimated-payables")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("sourceType", "PURCHASE_RECEIPT", "sourceId", 8801,
                        "purchaseOrderId", 8001, "orderCode", "CG-EST-1",
                        "supplierId", 6001, "supplierName", "供应商E",
                        "amount", 500))),
                PHASE10_TENANT, "SHARED", PHASE10_USER)).asText();

        JsonNode duplicate = raw(auth(post("/api/v1/finance/estimated-payables")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("sourceType", "PURCHASE_RECEIPT", "sourceId", 8801,
                        "supplierId", 6001, "supplierName", "供应商E", "amount", 500))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        assertThat(duplicate.path("code").asText()).isEqualTo("A0409");

        data(auth(post("/api/v1/finance/estimated-payables/" + estimatedId + "/offsets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("invoiceId", 9901, "amount", 300))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        JsonNode partial = byId(data(auth(get("/api/v1/finance/estimated-payables")
                .param("keyword", "CG-EST-1"), PHASE10_TENANT, "SHARED", PHASE10_USER))
                .path("records"), estimatedId);
        assertThat(partial.path("status").asText()).isEqualTo("PARTIAL");
        assertDecimal(partial.path("balance"), "200");

        JsonNode overOffset = raw(auth(post("/api/v1/finance/estimated-payables/"
                + estimatedId + "/offsets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("invoiceId", 9902, "amount", 300))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        assertThat(overOffset.path("code").asText()).isEqualTo("A0409");

        data(auth(post("/api/v1/finance/estimated-payables/" + estimatedId + "/offsets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("invoiceId", 9902, "amount", 200))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        JsonNode closed = byId(data(auth(get("/api/v1/finance/estimated-payables")
                .param("keyword", "CG-EST-1"), PHASE10_TENANT, "SHARED", PHASE10_USER))
                .path("records"), estimatedId);
        assertThat(closed.path("status").asText()).isEqualTo("CLOSED");
        assertDecimal(closed.path("offsetAmount"), "500");

        JsonNode offsetClosed = raw(auth(post("/api/v1/finance/estimated-payables/"
                + estimatedId + "/offsets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("invoiceId", 9903, "amount", 1))),
                PHASE10_TENANT, "SHARED", PHASE10_USER));
        assertThat(offsetClosed.path("code").asText()).isEqualTo("A0409");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM finance_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, PHASE10_TENANT);
        assertThat(events).contains("estimated_payable.created", "estimated_payable.offset");
        Integer estimatedVouchers = shared.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ?"
                        + " AND source_type = 'ESTIMATED_PAYABLE' AND status = 'POSTED'"
                        + " AND deleted_at IS NULL",
                Integer.class, PHASE10_TENANT);
        Integer offsetVouchers = shared.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ?"
                        + " AND source_type = 'ESTIMATED_OFFSET' AND status = 'POSTED'"
                        + " AND deleted_at IS NULL",
                Integer.class, PHASE10_TENANT);
        assertThat(estimatedVouchers).isEqualTo(1);
        assertThat(offsetVouchers).isEqualTo(2);
    }

    @Test
    void contractConfirmedEventCreatesReceivableIdempotently() throws Exception {
        long eventTenant = 7731L;
        long eventId = 500001L;
        String payload = json.writeValueAsString(Map.of(
                "id", "9101", "code", "HT-EVT", "customerId", "5001",
                "totalAmount", 1000));
        Map<String, Object> envelope = Map.of(
                "sourceService", "sales", "eventId", eventId,
                "eventType", "contract.confirmed", "aggregateType", "CONTRACT",
                "aggregateId", "9101", "payload", payload);

        JsonNode first = data(post("/internal/events")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", eventTenant)
                .header("X-Tenant-Isolation", "SHARED")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(envelope)));
        assertThat(first.asBoolean()).isTrue();

        JsonNode duplicate = data(post("/internal/events")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", eventTenant)
                .header("X-Tenant-Isolation", "SHARED")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(envelope)));
        assertThat(duplicate.asBoolean()).isFalse();

        mvc.perform(post("/internal/events")
                        .header("X-Internal-Token", "wrong")
                        .header("X-Tenant-Id", eventTenant)
                        .header("X-Tenant-Isolation", "SHARED")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(envelope)))
                .andExpect(status().isUnauthorized());

        JsonNode receivables = data(auth(get("/api/v1/finance/receivables")
                .param("keyword", "HT-EVT"), eventTenant, "SHARED", 9731L));
        assertThat(receivables.path("total").asLong()).isEqualTo(1);
        JsonNode receivable = receivables.path("records").get(0);
        assertThat(receivable.path("sourceType").asText()).isEqualTo("CONTRACT");
        assertThat(receivable.path("customerId").asText()).isEqualTo("5001");
        assertDecimal(receivable.path("totalAmount"), "1000");
        assertThat(receivable.path("status").asText()).isEqualTo("UNPAID");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer inbox = shared.queryForObject(
                "SELECT COUNT(*) FROM finance_event_inbox"
                        + " WHERE tenant_id = ? AND source_service = 'sales'"
                        + " AND source_event_id = ?",
                Integer.class, eventTenant, eventId);
        assertThat(inbox).isEqualTo(1);
    }

    @Test
    void purchaseReceivedCreatesEstimatedPayableAndInvoiceOffsets() throws Exception {
        long tenant = 7741L;
        long userId = 9741L;
        long eventId = 700001L;
        String payload = json.writeValueAsString(Map.of(
                "id", "8002", "code", "CG-EVT2", "supplierId", "6001",
                "supplierName", "供应商E", "warehouseId", "3001",
                "lines", List.of(
                        Map.of("productId", "5001", "productName", "原料X",
                                "quantity", 10, "unitPrice", 5),
                        Map.of("productId", "5002", "productName", "原料Y",
                                "quantity", 5, "unitPrice", 10))));
        Map<String, Object> envelope = Map.of(
                "sourceService", "purchase", "eventId", eventId,
                "eventType", "purchase_order.received",
                "aggregateType", "PURCHASE_ORDER", "aggregateId", "8002",
                "payload", payload);

        assertThat(sendEvent(tenant, userId, envelope).asBoolean()).isTrue();
        JsonNode estimated = data(auth(get("/api/v1/finance/estimated-payables")
                .param("keyword", "CG-EVT2"), tenant, "SHARED", userId));
        assertThat(estimated.path("total").asLong()).isEqualTo(1);
        assertDecimal(estimated.path("records").get(0).path("amount"), "100");
        assertThat(estimated.path("records").get(0).path("status").asText())
                .isEqualTo("OPEN");

        String invoiceId = data(auth(post("/api/v1/finance/invoices"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("direction", "IN", "invoiceNo", "INV-EVT",
                        "partnerId", 6001, "partnerName", "供应商E",
                        "invoiceDate", "2026-12-06", "totalAmount", 100,
                        "purchaseOrderId", 8002)))).asText();
        assertThat(invoiceId).isNotBlank();

        JsonNode closed = data(auth(get("/api/v1/finance/estimated-payables")
                .param("keyword", "CG-EVT2"), tenant, "SHARED", userId));
        assertThat(closed.path("records").get(0).path("status").asText())
                .isEqualTo("CLOSED");
        assertDecimal(closed.path("records").get(0).path("offsetAmount"), "100");

        assertThat(sendEvent(tenant, userId, envelope).asBoolean()).isFalse();
        JsonNode stillOne = data(auth(get("/api/v1/finance/estimated-payables")
                .param("keyword", "CG-EVT2"), tenant, "SHARED", userId));
        assertThat(stillOne.path("total").asLong()).isEqualTo(1);

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> vouchers = shared.queryForList(
                "SELECT source_type FROM fin_voucher WHERE tenant_id = ?"
                        + " AND status = 'POSTED' AND deleted_at IS NULL",
                String.class, tenant);
        assertThat(vouchers).contains("ESTIMATED_PAYABLE", "INVOICE",
                "ESTIMATED_OFFSET");
        Map<String, BigDecimal> entries = new java.util.HashMap<>();
        shared.query("""
                SELECT a.code, e.debit, e.credit FROM fin_voucher v
                JOIN fin_voucher_entry e ON e.voucher_id = v.id
                  AND e.tenant_id = v.tenant_id
                JOIN fin_account a ON a.id = e.account_id
                  AND a.tenant_id = e.tenant_id
                WHERE v.tenant_id = ? AND v.source_type = 'ESTIMATED_OFFSET'
                """, rs -> {
                    entries.put(rs.getString("code") + ":debit",
                            rs.getBigDecimal("debit"));
                    entries.put(rs.getString("code") + ":credit",
                            rs.getBigDecimal("credit"));
                }, tenant);
        assertThat(entries.get("2203:debit")).isEqualByComparingTo("100");
        assertThat(entries.get("1405:credit")).isEqualByComparingTo("100");
    }

    private JsonNode sendEvent(long tenant, long userId, Map<String, Object> envelope)
            throws Exception {
        return data(post("/internal/events")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(envelope)));
    }

    @Test
    void deliveryConfirmedPostsRevenueAndCostVouchers() throws Exception {
        long tenant = 7751L;
        long userId = 9751L;
        String payload = json.writeValueAsString(Map.of(
                "id", "9201", "code", "FH-EVT2", "contractId", "7101",
                "customerId", "5001", "warehouseId", "3001",
                "totalAmount", 1000, "totalCost", 600,
                "lines", List.of(Map.of("contractItemId", "1",
                        "productId", "5001", "quantity", 10, "costAmount", 600))));
        Map<String, Object> envelope = Map.of(
                "sourceService", "sales", "eventId", 800001L,
                "eventType", "delivery.confirmed", "aggregateType", "DELIVERY",
                "aggregateId", "9201", "payload", payload);

        assertThat(sendEvent(tenant, userId, envelope).asBoolean()).isTrue();
        assertThat(sendEvent(tenant, userId, envelope).asBoolean()).isFalse();

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer vouchers = shared.queryForObject(
                "SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ?"
                        + " AND source_type = 'DELIVERY' AND status = 'POSTED'"
                        + " AND deleted_at IS NULL",
                Integer.class, tenant);
        assertThat(vouchers).isEqualTo(1);

        Map<String, BigDecimal> entries = new java.util.HashMap<>();
        shared.query("""
                SELECT a.code, e.debit, e.credit FROM fin_voucher v
                JOIN fin_voucher_entry e ON e.voucher_id = v.id
                  AND e.tenant_id = v.tenant_id
                JOIN fin_account a ON a.id = e.account_id
                  AND a.tenant_id = e.tenant_id
                WHERE v.tenant_id = ? AND v.source_type = 'DELIVERY'
                """, rs -> {
                    String code = rs.getString("code");
                    entries.put(code + ":debit", rs.getBigDecimal("debit"));
                    entries.put(code + ":credit", rs.getBigDecimal("credit"));
                }, tenant);
        assertThat(entries.get("1122:debit")).isEqualByComparingTo("1000");
        assertThat(entries.get("6001:credit")).isEqualByComparingTo("1000");
        assertThat(entries.get("6401:debit")).isEqualByComparingTo("600");
        assertThat(entries.get("1405:credit")).isEqualByComparingTo("600");

        JsonNode receivables = data(auth(get("/api/v1/finance/receivables"),
                tenant, "SHARED", userId));
        assertThat(receivables.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationAndDefaultChart() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_finance");

        JsonNode accounts = data(auth(get("/api/v1/finance/accounts"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(accounts.size()).isEqualTo(14);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/finance/accounts")).andExpect(status().isUnauthorized());
    }

    private String accountId(JsonNode accounts, String code) {
        for (JsonNode account : accounts) {
            if (code.equals(account.path("code").asText())) {
                return account.path("id").asText();
            }
        }
        throw new AssertionError("account not found: " + code);
    }

    private JsonNode findRow(JsonNode rows, String code) {
        for (JsonNode row : rows) {
            if (code.equals(row.path("code").asText())) {
                return row;
            }
        }
        throw new AssertionError("row not found: " + code);
    }

    private JsonNode byId(JsonNode records, String id) {
        for (JsonNode node : records) {
            if (id.equals(node.path("id").asText())) {
                return node;
            }
        }
        throw new AssertionError("record not found: " + id);
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder) {
        return auth(builder, TENANT, "SHARED", USER);
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder,
                                               long tenantId, String isolation, long userId) {
        return builder.header("X-Tenant-Id", tenantId)
                .header("X-Tenant-Isolation", isolation)
                .header("X-User-Id", userId)
                .header("X-User-Roles", "R_SUPER");
    }

    private JsonNode data(MockHttpServletRequestBuilder builder) throws Exception {
        JsonNode node = raw(builder);
        assertThat(node.path("code").asText()).isEqualTo("0000");
        return node.path("data");
    }

    private JsonNode raw(MockHttpServletRequestBuilder builder) throws Exception {
        String response = mvc.perform(builder)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private String body(Map<String, ?> body) {
        return json.writeValueAsString(body);
    }

    private static void assertDecimal(JsonNode node, String expected) {
        assertThat(new BigDecimal(node.asText())).isEqualByComparingTo(expected);
    }
}
