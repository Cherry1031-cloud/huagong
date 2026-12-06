package com.huagong.erp.inventory;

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
class InventoryApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7501L;
    private static final long OTHER_TENANT = 7502L;
    private static final long SCHEMA_TENANT = 7511L;
    private static final long USER = 9501L;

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
        registry.add("service.tenant.service-name", () -> "inventory");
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
        registry.add("SERVICE_NODE_ID", () -> "1");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.sql.init.mode", () -> "never");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Test
    void stockInOutTransferStocktakeAndQueries() throws Exception {
        String productId = data(auth(post("/api/v1/inventory/products"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "产品A", "unit", "件", "salePrice", 10))))
                .asText();
        String warehouse1 = data(auth(post("/api/v1/inventory/warehouses"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "主仓")))).asText();
        String warehouse2 = data(auth(post("/api/v1/inventory/warehouses"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "分仓")))).asText();
        data(auth(post("/api/v1/inventory/locations"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("warehouseId", warehouse1, "code", "A-01",
                        "name", "A区01"))));

        String stockInId = data(auth(post("/api/v1/inventory/stock-ins"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "warehouseId", warehouse1,
                        "items", List.of(Map.of(
                                "productId", productId,
                                "productName", "产品A",
                                "batchNo", "B1",
                                "quantity", 10,
                                "unitPrice", 5)))))).asText();
        data(auth(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm")));

        JsonNode stock = data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId)));
        assertThat(stock.path("records").size()).isEqualTo(1);
        assertDecimal(stock.path("records").get(0).path("quantity"), "10");

        JsonNode batches = data(auth(get("/api/v1/inventory/batches")
                .param("productId", productId)));
        assertThat(batches.path("records").size()).isEqualTo(1);
        assertDecimal(batches.path("records").get(0).path("quantity"), "10");

        String stockOutId = data(auth(post("/api/v1/inventory/stock-outs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "warehouseId", warehouse1,
                        "items", List.of(Map.of(
                                "productId", productId,
                                "productName", "产品A",
                                "batchNo", "B1",
                                "quantity", 4,
                                "unitPrice", 5)))))).asText();
        data(auth(post("/api/v1/inventory/stock-outs/" + stockOutId + "/confirm")));
        JsonNode afterOut = data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId)));
        assertDecimal(afterOut.path("records").get(0).path("quantity"), "6");

        String tooMany = data(auth(post("/api/v1/inventory/stock-outs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "warehouseId", warehouse1,
                        "items", List.of(Map.of(
                                "productId", productId,
                                "productName", "产品A",
                                "quantity", 100)))))).asText();
        JsonNode insufficient = raw(auth(post("/api/v1/inventory/stock-outs/"
                + tooMany + "/confirm")));
        assertThat(insufficient.path("code").asText()).isEqualTo("A0409");

        String transferId = data(auth(post("/api/v1/inventory/transfers"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "fromWarehouseId", warehouse1,
                        "toWarehouseId", warehouse2,
                        "items", List.of(Map.of(
                                "productId", productId,
                                "productName", "产品A",
                                "quantity", 2,
                                "unitPrice", 5)))))).asText();
        data(auth(post("/api/v1/inventory/transfers/" + transferId + "/confirm")));
        assertDecimal(data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId).param("warehouseId", warehouse1)))
                .path("records").get(0).path("quantity"), "4");
        assertDecimal(data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId).param("warehouseId", warehouse2)))
                .path("records").get(0).path("quantity"), "2");

        String stocktakeId = data(auth(post("/api/v1/inventory/stocktakes"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "warehouseId", warehouse1,
                        "items", List.of(Map.of(
                                "productId", productId,
                                "productName", "产品A",
                                "actualQty", 3,
                                "unitPrice", 5)))))).asText();
        data(auth(post("/api/v1/inventory/stocktakes/" + stocktakeId + "/confirm")));
        JsonNode afterCount = data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId).param("warehouseId", warehouse1)));
        assertDecimal(afterCount.path("records").get(0).path("quantity"), "3");

        JsonNode transactions = data(auth(get("/api/v1/inventory/transactions")
                .param("productId", productId)));
        assertThat(transactions.path("total").asLong()).isGreaterThanOrEqualTo(5);

        data(auth(post("/api/v1/inventory/serials"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", productId, "warehouseId", warehouse1,
                        "serialNo", "SN-001", "status", "IN_STOCK"))));
        JsonNode serials = data(auth(get("/api/v1/inventory/serials")
                .param("keyword", "SN-001")));
        assertThat(serials.path("total").asLong()).isEqualTo(1);

        JsonNode other = data(auth(get("/api/v1/inventory/stocks"),
                OTHER_TENANT, "SHARED", 9502L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void purchaseAndSalesEventsCreateConfirmedStockDocuments() throws Exception {
        long tenant = 7521L;
        long userId = 9521L;
        String productId = data(auth(post("/api/v1/inventory/products"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "产品E", "unit", "件")))).asText();
        String warehouseId = data(auth(post("/api/v1/inventory/warehouses"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "事件仓")))).asText();

        String purchasePayload = json.writeValueAsString(Map.of(
                "id", "8001", "code", "CG-EVT", "supplierId", "6001",
                "warehouseId", warehouseId,
                "lines", List.of(Map.of("productId", productId,
                        "productName", "产品E", "quantity", 10, "unitPrice", 5))));
        Map<String, Object> received = Map.of(
                "sourceService", "purchase", "eventId", 600001L,
                "eventType", "purchase_order.received", "aggregateType", "PURCHASE_ORDER",
                "aggregateId", "8001", "payload", purchasePayload);
        assertThat(sendEvent(tenant, userId, received).asBoolean()).isTrue();
        assertThat(sendEvent(tenant, userId, received).asBoolean()).isFalse();

        JsonNode afterIn = data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId), tenant, "SHARED", userId));
        assertDecimal(afterIn.path("records").get(0).path("quantity"), "10");

        String deliveryPayload = json.writeValueAsString(Map.of(
                "id", "9001", "code", "FH-EVT", "contractId", "7001",
                "warehouseId", warehouseId,
                "lines", List.of(Map.of("contractItemId", "1",
                        "productId", productId, "quantity", 4, "costAmount", 20))));
        Map<String, Object> delivered = Map.of(
                "sourceService", "sales", "eventId", 600002L,
                "eventType", "delivery.confirmed", "aggregateType", "DELIVERY",
                "aggregateId", "9001", "payload", deliveryPayload);
        assertThat(sendEvent(tenant, userId, delivered).asBoolean()).isTrue();

        String returnPayload = json.writeValueAsString(Map.of(
                "id", "9101", "code", "TH-EVT", "customerId", "5001",
                "warehouseId", warehouseId,
                "lines", List.of(Map.of("productId", productId,
                        "quantity", 1, "amount", 10))));
        Map<String, Object> returned = Map.of(
                "sourceService", "sales", "eventId", 600003L,
                "eventType", "return.confirmed", "aggregateType", "SALES_RETURN",
                "aggregateId", "9101", "payload", returnPayload);
        assertThat(sendEvent(tenant, userId, returned).asBoolean()).isTrue();

        JsonNode finalStock = data(auth(get("/api/v1/inventory/stocks")
                .param("productId", productId), tenant, "SHARED", userId));
        assertDecimal(finalStock.path("records").get(0).path("quantity"), "7");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer confirmedIns = shared.queryForObject(
                "SELECT COUNT(*) FROM inv_stock_in WHERE tenant_id = ? AND status = 'CONFIRMED'",
                Integer.class, tenant);
        Integer confirmedOuts = shared.queryForObject(
                "SELECT COUNT(*) FROM inv_stock_out WHERE tenant_id = ? AND status = 'CONFIRMED'",
                Integer.class, tenant);
        Integer inbox = shared.queryForObject(
                "SELECT COUNT(*) FROM inventory_event_inbox WHERE tenant_id = ?",
                Integer.class, tenant);
        assertThat(confirmedIns).isEqualTo(2);
        assertThat(confirmedOuts).isEqualTo(1);
        assertThat(inbox).isEqualTo(3);
    }

    private JsonNode sendEvent(long tenant, long userId, Map<String, Object> envelope)
            throws Exception {
        return data(eventRequest(tenant, userId, envelope));
    }

    private JsonNode sendEventRaw(long tenant, long userId, Map<String, Object> envelope)
            throws Exception {
        return raw(eventRequest(tenant, userId, envelope));
    }

    private MockHttpServletRequestBuilder eventRequest(long tenant, long userId,
                                                       Map<String, Object> envelope) {
        return post("/internal/events")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(envelope));
    }

    @Test
    void failedConsumptionCreatesCompensationAndResolvesOnRetry() throws Exception {
        long tenant = 7531L;
        long userId = 9531L;
        String productId = data(auth(post("/api/v1/inventory/products"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "补偿产品", "unit", "件")))).asText();
        String warehouseId = data(auth(post("/api/v1/inventory/warehouses"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "补偿仓")))).asText();

        String payload = json.writeValueAsString(Map.of(
                "id", "9301", "code", "FH-COMP", "contractId", "7102",
                "warehouseId", warehouseId,
                "lines", List.of(Map.of("contractItemId", "1",
                        "productId", productId, "quantity", 5, "costAmount", 50))));
        Map<String, Object> envelope = Map.of(
                "sourceService", "sales", "eventId", 610001L,
                "eventType", "delivery.confirmed", "aggregateType", "DELIVERY",
                "aggregateId", "9301", "payload", payload);

        JsonNode failed = sendEventRaw(tenant, userId, envelope);
        assertThat(failed.path("code").asText()).isEqualTo("A0409");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Map<String, Object> compensation = shared.queryForMap(
                "SELECT id, status, attempts, last_error FROM inventory_event_compensation"
                        + " WHERE tenant_id = ? AND source_event_id = ?",
                tenant, 610001L);
        assertThat(compensation.get("status")).isEqualTo("OPEN");
        assertThat(((Number) compensation.get("attempts")).intValue()).isEqualTo(1);
        assertThat(String.valueOf(compensation.get("last_error"))).contains("库存不足");

        String stockInId = data(auth(post("/api/v1/inventory/stock-ins"), tenant,
                "SHARED", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("warehouseId", warehouseId,
                        "items", List.of(Map.of("productId", productId,
                                "productName", "补偿产品", "quantity", 5,
                                "unitPrice", 5)))))).asText();
        data(auth(post("/api/v1/inventory/stock-ins/" + stockInId + "/confirm"),
                tenant, "SHARED", userId));

        assertThat(sendEvent(tenant, userId, envelope).asBoolean()).isTrue();
        String resolved = shared.queryForObject(
                "SELECT status FROM inventory_event_compensation"
                        + " WHERE tenant_id = ? AND source_event_id = ?",
                String.class, tenant, 610001L);
        assertThat(resolved).isEqualTo("RESOLVED");

        envelope = Map.of("sourceService", "sales", "eventId", 610002L,
                "eventType", "delivery.confirmed", "aggregateType", "DELIVERY",
                "aggregateId", "9302", "payload", payload);
        assertThat(sendEventRaw(tenant, userId, envelope).path("code").asText())
                .isEqualTo("A0409");
        JsonNode open = data(get("/internal/compensations")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .param("status", "OPEN"));
        assertThat(open.path("total").asLong()).isEqualTo(1);
        String compensationId = open.path("records").get(0).path("id").asText();
        assertThat(data(post("/internal/compensations/" + compensationId + "/resolve")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")).asBoolean()).isTrue();
    }

    @Test
    void schemaTenantMigrationAndProduct() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_inventory");

        data(auth(post("/api/v1/inventory/products"), SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "租户产品"))));
        JsonNode products = data(auth(get("/api/v1/inventory/products"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(products.path("total").asLong()).isEqualTo(1);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/inventory/products")).andExpect(status().isUnauthorized());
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
