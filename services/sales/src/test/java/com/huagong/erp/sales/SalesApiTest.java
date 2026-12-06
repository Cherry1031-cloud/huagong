package com.huagong.erp.sales;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class SalesApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7401L;
    private static final long OTHER_TENANT = 7402L;
    private static final long SCHEMA_TENANT = 7411L;
    private static final long USER = 9401L;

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
        registry.add("service.tenant.service-name", () -> "sales");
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
    void quotationToContractToDeliveryReturnAndAfterSale() throws Exception {
        String quotationId = data(auth(post("/api/v1/sales/quotations"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "customerId", 5001,
                        "title", "年度销售报价",
                        "items", List.of(
                                Map.of("productName", "产品A", "quantity", 2, "unitPrice", 100,
                                        "taxRate", 0.13, "costPrice", 60),
                                Map.of("productName", "产品B", "quantity", 1, "unitPrice", 50,
                                        "taxRate", 0.13, "costPrice", 30)))))).asText();

        JsonNode quoteView = data(auth(get("/api/v1/sales/quotations/" + quotationId)));
        assertThat(quoteView.path("items").size()).isEqualTo(2);
        assertDecimal(quoteView.path("totalAmount"), "250");

        String contractId = data(auth(post("/api/v1/sales/quotations/" + quotationId + "/convert")))
                .asText();
        JsonNode contractView = data(auth(get("/api/v1/sales/contracts/" + contractId)));
        assertThat(contractView.path("status").asText()).isEqualTo("DRAFT");
        assertDecimal(contractView.path("totalAmount"), "250");
        assertThat(contractView.path("items").size()).isEqualTo(2);
        JsonNode quoteAfter = data(auth(get("/api/v1/sales/quotations/" + quotationId)));
        assertThat(quoteAfter.path("status").asText()).isEqualTo("CONVERTED");
        assertThat(quoteAfter.path("contractId").asText()).isEqualTo(contractId);

        String planId = data(auth(post("/api/v1/sales/contracts/" + contractId
                + "/payment-plans"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("planDate", "2026-12-31", "ratio", 0.5)))).asText();
        assertThat(planId).isNotBlank();
        JsonNode plans = data(auth(get("/api/v1/sales/contracts/" + contractId
                + "/payment-plans")));
        assertThat(plans.size()).isEqualTo(1);
        assertDecimal(plans.get(0).path("amount"), "125");

        data(auth(post("/api/v1/sales/contracts/" + contractId + "/confirm")));
        JsonNode confirmed = data(auth(get("/api/v1/sales/contracts/" + contractId)));
        assertThat(confirmed.path("status").asText()).isEqualTo("CONFIRMED");

        String contractItemId = contractView.path("items").get(0).path("id").asText();
        String deliveryId = data(auth(post("/api/v1/sales/deliveries"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "contractId", contractId,
                        "warehouseId", 1,
                        "items", List.of(Map.of(
                                "contractItemId", contractItemId,
                                "productName", "产品A",
                                "quantity", 1,
                                "unitPrice", 100,
                                "costPrice", 60)))))).asText();
        data(auth(post("/api/v1/sales/deliveries/" + deliveryId + "/confirm")));
        assertThat(data(auth(get("/api/v1/sales/deliveries/" + deliveryId)))
                .path("status").asText()).isEqualTo("CONFIRMED");

        String returnId = data(auth(post("/api/v1/sales/returns"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "customerId", 5001,
                        "warehouseId", 1,
                        "reason", "质量问题",
                        "items", List.of(Map.of(
                                "productId", 1,
                                "productName", "产品A",
                                "quantity", 1,
                                "unitPrice", 100,
                                "costPrice", 60)))))).asText();
        data(auth(post("/api/v1/sales/returns/" + returnId + "/confirm")));
        assertThat(data(auth(get("/api/v1/sales/returns/" + returnId)))
                .path("status").asText()).isEqualTo("CONFIRMED");

        String afterSaleId = data(auth(post("/api/v1/sales/after-sales"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("customerId", 5001, "contractId", contractId,
                        "type", "REPAIR", "description", "维修")))).asText();
        data(auth(put("/api/v1/sales/after-sales/" + afterSaleId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("customerId", 5001, "contractId", contractId,
                        "type", "REPAIR", "status", "CLOSED", "resolution", "已修复"))));
        JsonNode afterSale = data(auth(get("/api/v1/sales/after-sales/" + afterSaleId)));
        assertThat(afterSale.path("status").asText()).isEqualTo("CLOSED");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM sales_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("quotation.created", "quotation.converted",
                "contract.created", "contract.confirmed", "payment_plan.created",
                "delivery.confirmed", "return.confirmed", "after_sale.updated");

        JsonNode otherTenant = data(auth(get("/api/v1/sales/quotations"),
                OTHER_TENANT, "SHARED", 9402L));
        assertThat(otherTenant.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationAndQuotation() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_sales");

        JsonNode quotation = data(auth(post("/api/v1/sales/quotations"),
                SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "customerId", 6001,
                        "title", "SCHEMA 报价",
                        "items", List.of(Map.of("productName", "产品", "quantity", 1,
                                "unitPrice", 10))))));
        assertThat(quotation.asText()).isNotBlank();

        JsonNode page = data(auth(get("/api/v1/sales/quotations"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(page.path("total").asLong()).isEqualTo(1);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/sales/quotations")).andExpect(status().isUnauthorized());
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
        JsonNode node = read(response);
        assertThat(node.path("code").asText()).isEqualTo("0000");
        return node.path("data");
    }

    private String body(Map<String, ?> body) {
        return json.writeValueAsString(body);
    }

    private JsonNode read(String response) {
        return json.readTree(response);
    }

    private static void assertDecimal(JsonNode node, String expected) {
        assertThat(new BigDecimal(node.asText())).isEqualByComparingTo(expected);
    }
}
