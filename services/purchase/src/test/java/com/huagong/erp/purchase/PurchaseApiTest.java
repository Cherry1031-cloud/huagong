package com.huagong.erp.purchase;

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
class PurchaseApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7601L;
    private static final long OTHER_TENANT = 7602L;
    private static final long SCHEMA_TENANT = 7611L;
    private static final long USER = 9601L;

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
        registry.add("service.tenant.service-name", () -> "purchase");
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
    void supplierOrderPartialReceiptAndReturn() throws Exception {
        String supplierId = data(auth(post("/api/v1/purchase/suppliers"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "供应商A", "phone", "13800000000")))).asText();

        String orderId = data(auth(post("/api/v1/purchase/orders"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "supplierId", supplierId,
                        "orderDate", "2026-12-06",
                        "items", List.of(
                                Map.of("productId", 1, "productName", "原料A",
                                        "quantity", 10, "unitPrice", 10),
                                Map.of("productId", 2, "productName", "原料B",
                                        "quantity", 5, "unitPrice", 20)))))).asText();
        JsonNode order = data(auth(get("/api/v1/purchase/orders/" + orderId)));
        assertDecimal(order.path("totalAmount"), "200");
        assertThat(order.path("items").size()).isEqualTo(2);

        data(auth(post("/api/v1/purchase/orders/" + orderId + "/confirm")));
        assertThat(data(auth(get("/api/v1/purchase/orders/" + orderId)))
                .path("status").asText()).isEqualTo("CONFIRMED");

        String firstItemId = order.path("items").get(0).path("id").asText();
        data(auth(post("/api/v1/purchase/orders/" + orderId + "/receive"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "warehouseId", 1,
                        "lines", List.of(Map.of("itemId", firstItemId, "quantity", 4))))));
        JsonNode partial = data(auth(get("/api/v1/purchase/orders/" + orderId)));
        assertThat(partial.path("status").asText()).isEqualTo("PARTIAL");
        assertDecimal(partial.path("items").get(0).path("receivedQuantity"), "4");

        data(auth(post("/api/v1/purchase/orders/" + orderId + "/receive"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("warehouseId", 1, "lines", List.of()))));
        JsonNode received = data(auth(get("/api/v1/purchase/orders/" + orderId)));
        assertThat(received.path("status").asText()).isEqualTo("RECEIVED");
        assertDecimal(received.path("items").get(0).path("receivedQuantity"), "10");
        assertDecimal(received.path("items").get(1).path("receivedQuantity"), "5");

        String returnId = data(auth(post("/api/v1/purchase/returns"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "supplierId", supplierId,
                        "purchaseOrderId", orderId,
                        "warehouseId", 1,
                        "items", List.of(Map.of(
                                "productId", 1,
                                "productName", "原料A",
                                "quantity", 1,
                                "unitPrice", 10)))))).asText();
        data(auth(post("/api/v1/purchase/returns/" + returnId + "/confirm")));
        JsonNode purchaseReturn = data(auth(get("/api/v1/purchase/returns/" + returnId)));
        assertThat(purchaseReturn.path("status").asText()).isEqualTo("CONFIRMED");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM purchase_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("purchase_order.confirmed",
                "purchase_order.received", "purchase_return.confirmed");

        JsonNode other = data(auth(get("/api/v1/purchase/orders"),
                OTHER_TENANT, "SHARED", 9602L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationAndSupplier() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_purchase");

        data(auth(post("/api/v1/purchase/suppliers"), SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "租户供应商"))));
        JsonNode suppliers = data(auth(get("/api/v1/purchase/suppliers"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(suppliers.path("total").asLong()).isEqualTo(1);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/purchase/orders")).andExpect(status().isUnauthorized());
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
        String response = mvc.perform(builder)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(response);
        assertThat(node.path("code").asText()).isEqualTo("0000");
        return node.path("data");
    }

    private String body(Map<String, ?> body) {
        return json.writeValueAsString(body);
    }

    private static void assertDecimal(JsonNode node, String expected) {
        assertThat(new BigDecimal(node.asText())).isEqualByComparingTo(expected);
    }
}
