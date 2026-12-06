package com.huagong.erp.inventory;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
