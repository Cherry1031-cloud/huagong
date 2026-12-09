package com.huagong.erp.manufacturing;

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
class ManufacturingApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7901L;
    private static final long OTHER_TENANT = 7902L;
    private static final long SCHEMA_TENANT = 7911L;
    private static final long USER = 9901L;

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
        registry.add("service.tenant.service-name", () -> "manufacturing");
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
    void bomWorkOrderReleaseIssuesAndCompletion() throws Exception {
        String bomId = data(auth(post("/api/v1/manufacturing/boms"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "BOM-1", "productId", 4001,
                        "productName", "成品 A", "version", "1.0",
                        "items", List.of(
                                Map.of("componentId", 5001, "componentName", "原料 X",
                                        "quantity", 1, "lossRate", 0.1),
                                Map.of("componentId", 5002, "componentName", "原料 Y",
                                        "quantity", 2)))))).asText();
        data(auth(post("/api/v1/manufacturing/boms/" + bomId + "/activate")));
        JsonNode bom = data(auth(get("/api/v1/manufacturing/boms/" + bomId)));
        assertThat(bom.path("status").asText()).isEqualTo("ACTIVE");
        assertThat(bom.path("items").size()).isEqualTo(2);

        String orderId = data(auth(post("/api/v1/manufacturing/work-orders"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("bomId", bomId, "plannedQuantity", 100,
                        "plannedStart", "2026-12-10",
                        "plannedEnd", "2026-12-20")))).asText();
        data(auth(post("/api/v1/manufacturing/work-orders/" + orderId + "/release")));
        JsonNode released = data(auth(get("/api/v1/manufacturing/work-orders/" + orderId)));
        assertThat(released.path("status").asText()).isEqualTo("RELEASED");
        assertThat(new BigDecimal(
                material(released, 5001).path("requiredQuantity").asText()))
                .isEqualByComparingTo("110");
        assertThat(new BigDecimal(
                material(released, 5002).path("requiredQuantity").asText()))
                .isEqualByComparingTo("200");

        data(auth(post("/api/v1/manufacturing/work-orders/" + orderId + "/start")));
        data(auth(post("/api/v1/manufacturing/work-orders/" + orderId + "/issues"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("componentId", 5001, "quantity", 110,
                        "remark", "首批发料"))));
        JsonNode overIssue = raw(auth(
                post("/api/v1/manufacturing/work-orders/" + orderId + "/issues"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("componentId", 5001, "quantity", 1))));
        assertThat(overIssue.path("code").asText()).isEqualTo("A0409");

        data(auth(post("/api/v1/manufacturing/work-orders/" + orderId + "/complete"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("completedQuantity", 100))));
        JsonNode completed = data(auth(
                get("/api/v1/manufacturing/work-orders/" + orderId)));
        assertThat(completed.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(new BigDecimal(completed.path("completedQuantity").asText()))
                .isEqualByComparingTo("100");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM manufacturing_outbox"
                        + " WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("bom.created", "bom.activated", "work_order.created",
                "work_order.released", "work_order.started",
                "work_order.material_issued", "work_order.completed");

        JsonNode other = data(auth(get("/api/v1/manufacturing/boms"),
                OTHER_TENANT, "SHARED", 9902L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationOpensManufacturingSchema() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_manufacturing");

        String bomId = data(auth(post("/api/v1/manufacturing/boms"),
                SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "BOM-S1", "productName", "成品 S",
                        "version", "1.0", "items", List.of(Map.of(
                                "componentId", 5001, "componentName", "原料 X",
                                "quantity", 1)))))).asText();
        JsonNode page = data(auth(get("/api/v1/manufacturing/boms"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(page.path("total").asLong()).isEqualTo(1);
        assertThat(page.path("records").get(0).path("id").asText()).isEqualTo(bomId);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/manufacturing/boms"))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode material(JsonNode workOrder, long componentId) {
        for (JsonNode material : workOrder.path("materials")) {
            if (String.valueOf(componentId).equals(material.path("componentId").asText())) {
                return material;
            }
        }
        throw new AssertionError("material not found: " + componentId);
    }


    @Test
    void routingSchedulingOutsourcingCostAndBatchLink() throws Exception {
        String routingId = data(auth(post("/api/v1/manufacturing/routings"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "RT-1", "name", "成品 A 工艺",
                        "productId", 4001, "version", "V1",
                        "steps", List.of(
                                Map.of("stepNo", 1, "name", "下料", "workCenter", "WC1",
                                        "runMinutesUnit", 2),
                                Map.of("stepNo", 2, "name", "包装", "workCenter", "WC2",
                                        "runMinutesUnit", 1)))))).asText();
        JsonNode routings = data(auth(get("/api/v1/manufacturing/routings?keyword=RT-1")));
        assertThat(routings.size()).isEqualTo(1);
        assertThat(routings.get(0).path("steps").size()).isEqualTo(2);

        String bomId = data(auth(post("/api/v1/manufacturing/boms"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "BOM-EXT", "productName", "成品 A",
                        "version", "1.0", "items", List.of(Map.of(
                                "componentName", "原料", "quantity", 1)))))).asText();
        data(auth(post("/api/v1/manufacturing/boms/" + bomId + "/activate")));
        String orderId = data(auth(post("/api/v1/manufacturing/work-orders"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("bomId", bomId, "plannedQuantity", 10)))).asText();

        data(auth(put("/api/v1/manufacturing/work-orders/" + orderId + "/schedule"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("plannedStart", "2026-12-15",
                        "plannedEnd", "2026-12-20", "priority", 2))));
        String outsourcingId = data(auth(
                post("/api/v1/manufacturing/work-orders/" + orderId + "/outsourcing"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("operation", "电镀", "supplierName", "外协厂",
                        "quantity", 10, "price", 5)))).asText();
        data(auth(put("/api/v1/manufacturing/outsourcing/" + outsourcingId
                + "/status?status=SENT")));
        data(auth(put("/api/v1/manufacturing/work-orders/" + orderId + "/costs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("materialCost", 100, "laborCost", 50,
                        "overheadCost", 20))));
        data(auth(post("/api/v1/manufacturing/work-orders/" + orderId + "/batch-link"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("sourceBatchNo", "RAW-01",
                        "finishedBatchNo", "FIN-01", "quantity", 10))));

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer priority = shared.queryForObject("SELECT priority FROM mfg_work_order"
                + " WHERE id = ?", Integer.class, Long.valueOf(orderId));
        assertThat(priority).isEqualTo(2);
        BigDecimal total = shared.queryForObject("SELECT total_cost FROM mfg_work_order"
                + " WHERE id = ?", BigDecimal.class, Long.valueOf(orderId));
        assertThat(total).isEqualByComparingTo("170");
        String source = shared.queryForObject("SELECT source_batch_no FROM mfg_work_order"
                + " WHERE id = ?", String.class, Long.valueOf(orderId));
        assertThat(source).isEqualTo("RAW-01");
        Long links = shared.queryForObject("SELECT COUNT(*) FROM mfg_batch_link"
                + " WHERE work_order_id = ?", Long.class, Long.valueOf(orderId));
        assertThat(links).isEqualTo(1);
        String status = shared.queryForObject("SELECT status FROM mfg_outsourcing"
                + " WHERE id = ?", String.class, Long.valueOf(outsourcingId));
        assertThat(status).isEqualTo("SENT");
        assertThat(routingId).isNotBlank();
    }


    @Test
    void explodedBomIncludesSubBomComponents() throws Exception {
        String subBomId = data(auth(post("/api/v1/manufacturing/boms"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "SUB-BOM", "productName", "半成品",
                        "version", "1.0", "items", List.of(Map.of(
                                "componentName", "原料 Z", "quantity", 2)))))).asText();
        data(auth(post("/api/v1/manufacturing/boms/" + subBomId + "/activate")));
        String parentBomId = data(auth(post("/api/v1/manufacturing/boms"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "PARENT-BOM", "productName", "成品 B",
                        "version", "1.0", "items", List.of(Map.of(
                                "componentName", "半成品", "quantity", 3,
                                "subBomId", Long.valueOf(subBomId))))))).asText();
        data(auth(post("/api/v1/manufacturing/boms/" + parentBomId + "/activate")));

        JsonNode exploded = data(auth(get("/api/v1/manufacturing/boms/" + parentBomId
                + "/exploded?quantity=2")));
        assertThat(exploded.size()).isEqualTo(2);
        assertThat(new BigDecimal(exploded.get(0).path("quantity").asText()))
                .isEqualByComparingTo("6");
        assertThat(new BigDecimal(exploded.get(1).path("quantity").asText()))
                .isEqualByComparingTo("12");
        assertThat(exploded.get(1).path("level").asInt()).isEqualTo(1);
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
}
