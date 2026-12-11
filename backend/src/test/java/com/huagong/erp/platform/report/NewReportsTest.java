package com.huagong.erp.platform.report;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NewReportsTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    private String token;
    private long adminId;

    @BeforeEach
    void login() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "userName", "admin", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(response).path("data").path("token").asText();
        adminId = jdbc.queryForObject(
                "SELECT id FROM sys_user WHERE username = 'admin' LIMIT 1", Long.class);
    }

    @Test
    void priceLedgerShowsBatchPricesAndAverages() throws Exception {
        long productId = IdWorker.getId();
        String batch = "PB" + UUID.randomUUID().toString().substring(0, 6);
        long inId = insertStock("in", batch, productId, "10", "10");
        long outId = insertSaleTransaction(batch, productId, "4", "20");

        JsonNode ledger = getJson("/api/v1/reports/product-price-ledger?productId="
                + productId + "&year=" + LocalDate.now().getYear());
        assertThat(ledger.path("code").asText()).isEqualTo("0000");
        JsonNode summary = ledger.path("data").path("summary");
        assertThat(summary.path("purchaseAverage").asDouble()).isEqualTo(10.0);
        assertThat(summary.path("saleAverage").asDouble()).isEqualTo(20.0);
        String entries = ledger.path("data").path("entries").toString();
        assertThat(entries).contains(batch).contains("\"PURCHASE\"").contains("\"SALE\"");
    }

    @Test
    void shippedUnreceivedAndCompanySummaryReflectDeliveryAndReceipts() throws Exception {
        long customerId = insertCustomer();
        long contractId = insertContract(customerId, "210");
        insertPlan(contractId, customerId, "200", "50");
        insertDelivery(contractId, "200");

        JsonNode shipped = getJson("/api/v1/dashboard/shipped-unreceived");
        String code = jdbc.queryForObject(
                "SELECT code FROM sal_contract WHERE id = ?", String.class, contractId);
        JsonNode row = null;
        for (JsonNode item : shipped.path("data")) {
            if (item.path("code").asText().equals(code)) {
                row = item;
            }
        }
        assertThat(row).isNotNull();
        assertThat(row.path("unpaidAmount").asDouble()).isEqualTo(150.0);

        JsonNode companies = getJson("/api/v1/dashboard/company-summary");
        assertThat(companies.path("data").isArray()).isTrue();
        assertThat(companies.path("data").size()).isGreaterThanOrEqualTo(1);
        assertThat(companies.path("data").toString()).contains("contractAmount");
    }

    @Test
    void workLogCountsReceiptsAndAttendance() throws Exception {
        long customerId = insertCustomer();
        long contractId = insertContract(customerId, "100");
        long planId = insertPlan(contractId, customerId, "100", "0");
        insertReceipt(planId, contractId, customerId, "100");
        insertLateClock();

        JsonNode report = getJson("/api/v1/crm/work-logs?date=" + LocalDate.now());
        JsonNode employee = null;
        for (JsonNode item : report.path("data").path("employees")) {
            if (item.path("ownerId").asText().equals(String.valueOf(adminId))) {
                employee = item;
            }
        }
        assertThat(employee).isNotNull();
        assertThat(employee.path("receiptCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(employee.path("receiptAmount").asDouble()).isGreaterThanOrEqualTo(100.0);
        assertThat(employee.path("attendanceIssueCount").asLong()).isGreaterThanOrEqualTo(1);
    }

    private long insertCustomer() {
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO crm_customer
                  (id, tenant_id, code, name, type, status, created_at, updated_at, version)
                VALUES (?, 1, ?, ?, 'COMPANY', 1, NOW(3), NOW(3), 0)
                """, id, "T" + id, "测试客户" + id);
        return id;
    }

    private long insertContract(long customerId, String amount) {
        long id = IdWorker.getId();
        long companyId = jdbc.queryForObject(
                "SELECT id FROM sys_company WHERE tenant_id = 1 AND is_default = 1 LIMIT 1",
                Long.class);
        jdbc.update("""
                INSERT INTO sal_contract
                  (id, tenant_id, code, customer_id, title, status, sign_date, company_id,
                   total_amount, owner_id, created_at, updated_at, version)
                VALUES (?, 1, ?, ?, '测试合同', 'ACTIVE', ?, ?, ?, ?, NOW(3), NOW(3), 0)
                """, id, "TC" + id, customerId, LocalDate.now(), companyId,
                new BigDecimal(amount), adminId);
        return id;
    }

    private long insertPlan(long contractId, long customerId, String amount, String received) {
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sal_payment_plan
                  (id, tenant_id, contract_id, customer_id, seq, plan_date, amount,
                   received_amount, status, created_at, updated_at, version)
                VALUES (?, 1, ?, ?, 1, ?, ?, ?, 'PARTIAL', NOW(3), NOW(3), 0)
                """, id, contractId, customerId, LocalDate.now(),
                new BigDecimal(amount), new BigDecimal(received));
        return id;
    }

    private void insertDelivery(long contractId, String amount) {
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO sal_delivery
                  (id, tenant_id, code, contract_id, warehouse_id, delivery_date, shipped_at,
                   status, total_quantity, total_amount, created_at, updated_at, version)
                VALUES (?, 1, ?, ?, 1, ?, ?, 'SHIPPED', 1, ?, NOW(3), NOW(3), 0)
                """, id, "TD" + id, contractId, LocalDate.now(),
                LocalDateTime.now(), new BigDecimal(amount));
    }

    private long insertStock(String type, String batch, long productId, String qty, String price) {
        long docId = IdWorker.getId();
        long itemId = IdWorker.getId();
        String table = "in".equals(type) ? "inv_stock_in" : "inv_stock_out";
        String itemTable = table + "_item";
        String fk = "in".equals(type) ? "stock_in_id" : "stock_out_id";
        jdbc.update("INSERT INTO " + table + """
                (id, tenant_id, code, warehouse_id, biz_date, status,
                 total_quantity, total_amount, created_at, updated_at, version)
                VALUES (?, 1, ?, 1, ?, 'CONFIRMED', ?, ?, NOW(3), NOW(3), 0)
                """, docId, "T" + docId, LocalDate.now(), new BigDecimal(qty),
                new BigDecimal(qty).multiply(new BigDecimal(price)));
        jdbc.update("INSERT INTO " + itemTable + " (id, tenant_id, " + fk + """
                , product_id, product_name, batch_no, quantity, unit_price, amount,
                 created_at, updated_at, version)
                VALUES (?, 1, ?, ?, '测试产品', ?, ?, ?, ?, NOW(3), NOW(3), 0)
                """, itemId, docId, productId, batch, new BigDecimal(qty),
                new BigDecimal(price), new BigDecimal(qty).multiply(new BigDecimal(price)));
        return docId;
    }

    private long insertSaleTransaction(String batch, long productId, String qty, String price) {
        long txId = IdWorker.getId();
        jdbc.update("""
                INSERT INTO inv_inventory_transaction
                  (id, tenant_id, product_id, warehouse_id, biz_type, biz_id, biz_no, batch_no,
                   direction, quantity, before_qty, after_qty, unit_price, unit_cost, cost_amount,
                   occurred_at, created_at)
                VALUES (?, 1, ?, 1, 'SALES_DELIVERY', ?, ?, ?, 'OUT', ?, 0, 0, ?, ?, 0, NOW(3), NOW(3))
                """, txId, productId, txId, "XC" + txId, batch,
                new BigDecimal(qty), new BigDecimal(price), new BigDecimal(price));
        return txId;
    }

    private void insertReceipt(long planId, long contractId, long customerId, String amount) {
        jdbc.update("""
                INSERT INTO sal_receipt_record
                  (id, tenant_id, plan_id, contract_id, customer_id, amount, received_by,
                   received_at, receive_date, created_at, updated_at, version)
                VALUES (?, 1, ?, ?, ?, ?, ?, NOW(3), ?, NOW(3), NOW(3), 0)
                """, IdWorker.getId(), planId, contractId, customerId,
                new BigDecimal(amount), adminId, LocalDate.now());
    }

    private void insertLateClock() {
        jdbc.update("""
                INSERT INTO hr_attendance_clock
                  (id, tenant_id, user_id, work_date, clock_type, clock_time, method, status,
                   created_at, updated_at, version)
                VALUES (?, 1, ?, ?, 'IN', NOW(3), 'WIFI', 'LATE', NOW(3), NOW(3), 0)
                """, IdWorker.getId(), adminId, LocalDate.now());
    }

    private JsonNode getJson(String url) throws Exception {
        String response = mvc.perform(get(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }
}
