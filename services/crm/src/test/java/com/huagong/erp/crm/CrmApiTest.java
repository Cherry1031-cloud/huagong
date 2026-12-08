package com.huagong.erp.crm;

import com.huagong.erp.common.outbox.OutboxRelay;
import com.sun.net.httpserver.HttpServer;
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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class CrmApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long SHARED_TENANT = 7001L;
    private static final long OTHER_TENANT = 7002L;
    private static final long SCHEMA_TENANT = 7101L;
    private static final long USER = 9001L;

    private static final AtomicInteger EVENT_DELIVERIES = new AtomicInteger();
    private static final AtomicReference<String> LAST_EVENT_TENANT = new AtomicReference<>();
    private static final HttpServer EVENT_SERVER = startEventServer();

    private static HttpServer startEventServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/events", exchange -> {
                LAST_EVENT_TENANT.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
                EVENT_DELIVERIES.incrementAndGet();
                respond(exchange, "{\"code\":\"0000\",\"msg\":\"ok\"}");
            });
            server.createContext("/fail", exchange ->
                    respond(exchange, "{\"code\":\"A0400\",\"msg\":\"rejected\"}"));
            server.start();
            return server;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body)
            throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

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
        registry.add("service.tenant.service-name", () -> "crm");
        registry.add("service.tenant.shared-url", () -> jdbcUrl("control"));
        registry.add("service.tenant.shared-username", MYSQL::getUsername);
        registry.add("service.tenant.shared-password", MYSQL::getPassword);
        registry.add("service.tenant.url-template", () -> jdbcUrl("%s"));
        registry.add("service.tenant.username", MYSQL::getUsername);
        registry.add("service.tenant.password", MYSQL::getPassword);
        registry.add("service.migration.enabled", () -> "true");
        registry.add("service.migration.apply-enabled", () -> "true");
        registry.add("service.migration.backup-before-upgrade", () -> "true");
        registry.add("service.outbox.relay-delay-ms", () -> "3600000");
        registry.add("service.outbox.max-attempts", () -> "1");
        registry.add("service.outbox.routes", () ->
                "customer.created=http://127.0.0.1:" + EVENT_SERVER.getAddress().getPort()
                        + "/internal/events;lead.created=http://127.0.0.1:"
                        + EVENT_SERVER.getAddress().getPort() + "/fail");
        registry.add("service.internal-token", () -> TOKEN);
        registry.add("SERVICE_NODE_ID", () -> "1");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.sql.init.mode", () -> "never");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private OutboxRelay relay;

    @Test
    void sharedTenantCrudOutboxAndIsolation() throws Exception {
        String customerId = data(post("/api/v1/crm/customers")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .header("X-User-Roles", "R_SUPER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "name", "Acme 客户",
                        "phone", "13800000001",
                        "creditLimit", 10000,
                        "level", "A"))))
                .asText();

        JsonNode page = read(mvc.perform(get("/api/v1/crm/customers")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .param("keyword", "Acme"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(page.path("code").asText()).isEqualTo("0000");
        assertThat(page.path("data").path("total").asLong()).isEqualTo(1);
        assertThat(page.path("data").path("records").get(0).path("name").asText())
                .isEqualTo("Acme 客户");

        JsonNode credit = read(mvc.perform(get("/api/v1/crm/customers/" + customerId + "/credit")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(new java.math.BigDecimal(
                credit.path("data").path("creditLimit").asText()))
                .isEqualByComparingTo("10000");

        // Update and contact creation.
        mvc.perform(put("/api/v1/crm/customers/" + customerId)
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("name", "Acme 客户-更新", "level", "B"))))
                .andExpect(status().isOk());
        String contactId = data(post("/api/v1/crm/customers/" + customerId + "/contacts")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "张三", "mobile", "13900000000",
                        "isPrimary", 1)))).asText();
        JsonNode contacts = read(mvc.perform(get("/api/v1/crm/customers/" + customerId
                        + "/contacts")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(contacts.path("data").size()).isEqualTo(1);
        assertThat(contacts.path("data").get(0).path("id").asText()).isEqualTo(contactId);

        // Lead conversion.
        String leadId = data(post("/api/v1/crm/leads")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "线索客户", "phone", "13700000000",
                        "source", "WEB")))).asText();
        JsonNode converted = read(mvc.perform(post("/api/v1/crm/leads/" + leadId + "/convert")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(converted.path("code").asText()).isEqualTo("0000");
        assertThat(converted.path("data").asText()).isNotBlank();
        JsonNode lead = read(mvc.perform(get("/api/v1/crm/leads/" + leadId)
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(lead.path("data").path("status").asText()).isEqualTo("CONVERTED");

        // Follow-up.
        mvc.perform(post("/api/v1/crm/follow-ups")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("customerId", customerId, "type", "PHONE",
                                "content", "电话回访"))))
                .andExpect(status().isOk());
        JsonNode followUps = read(mvc.perform(get("/api/v1/crm/customers/" + customerId
                        + "/follow-ups")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(followUps.path("data").path("total").asLong()).isEqualTo(1);

        // Tenant isolation: another tenant does not see this customer.
        JsonNode other = read(mvc.perform(get("/api/v1/crm/customers")
                        .header("X-Tenant-Id", OTHER_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", 9002))
                .andReturn().getResponse().getContentAsString());
        assertThat(other.path("data").path("total").asLong()).isZero();

        // Outbox rows are written and can be relayed.
        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer pending = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                Integer.class, SHARED_TENANT);
        assertThat(pending).isGreaterThan(0);
        relay.relayOnce();
        Integer published = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_outbox WHERE tenant_id = ? AND status = 'PUBLISHED'",
                Integer.class, SHARED_TENANT);
        assertThat(published).isGreaterThan(0);
        assertThat(EVENT_DELIVERIES.get()).isGreaterThan(0);
        assertThat(LAST_EVENT_TENANT.get()).isEqualTo(String.valueOf(SHARED_TENANT));
        Integer failed = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_outbox WHERE tenant_id = ?"
                        + " AND event_type = 'lead.created' AND status = 'FAILED'",
                Integer.class, SHARED_TENANT);
        assertThat(failed).isGreaterThan(0);

        JsonNode summary = data(get("/internal/outbox/summary")
                .header("X-Internal-Token", TOKEN));
        assertThat(summary.path("statuses").path("FAILED").asLong()).isGreaterThan(0);
        Long failedId = shared.queryForObject(
                "SELECT id FROM crm_outbox WHERE tenant_id = ?"
                        + " AND event_type = 'lead.created' AND status = 'FAILED'"
                        + " ORDER BY id LIMIT 1",
                Long.class, SHARED_TENANT);
        JsonNode retried = data(post("/internal/outbox/retry")
                .param("eventId", String.valueOf(failedId))
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED"));
        assertThat(retried.asBoolean()).isTrue();
        Integer requeued = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_outbox WHERE id = ?"
                        + " AND status = 'PENDING' AND attempts = 0",
                Integer.class, failedId);
        assertThat(requeued).isEqualTo(1);

        mvc.perform(delete("/api/v1/crm/customers/" + customerId)
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER))
                .andExpect(status().isOk());
        JsonNode afterDelete = read(mvc.perform(get("/api/v1/crm/customers")
                        .header("X-Tenant-Id", SHARED_TENANT)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .param("keyword", "Acme"))
                .andReturn().getResponse().getContentAsString());
        assertThat(afterDelete.path("data").path("total").asLong()).isZero();
    }

    @Test
    void customFieldDefinitionsAndValues() throws Exception {
        long tenant = 7003L;
        String defId = data(post("/api/v1/crm/custom-fields")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("entityType", "CUSTOMER", "fieldKey", "taxNo",
                        "label", "税号", "fieldType", "TEXT", "required", true)))).asText();
        data(post("/api/v1/crm/custom-fields")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("entityType", "CUSTOMER", "fieldKey", "grade",
                        "label", "客户等级", "fieldType", "SELECT",
                        "options", java.util.List.of("A", "B")))));

        JsonNode definitions = data(get("/api/v1/crm/custom-fields")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("entityType", "CUSTOMER"));
        assertThat(definitions.size()).isEqualTo(2);

        data(put("/api/v1/crm/custom-fields/values")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("entityType", "CUSTOMER", "entityId", "123",
                        "values", Map.of("taxNo", "91310000TEST", "grade", "A")))));
        JsonNode values = data(get("/api/v1/crm/custom-fields/values")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("entityType", "CUSTOMER")
                .param("entityId", "123"));
        assertThat(values.path("values").path("taxNo").asText()).isEqualTo("91310000TEST");
        assertThat(values.path("values").path("grade").asText()).isEqualTo("A");

        JsonNode missingRequired = read(mvc.perform(put("/api/v1/crm/custom-fields/values")
                        .header("X-Tenant-Id", tenant)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("entityType", "CUSTOMER", "entityId", "123",
                                "values", Map.of("grade", "A")))))
                .andReturn().getResponse().getContentAsString());
        assertThat(missingRequired.path("code").asText()).isEqualTo("A0400");

        JsonNode badOption = read(mvc.perform(put("/api/v1/crm/custom-fields/values")
                        .header("X-Tenant-Id", tenant)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("entityType", "CUSTOMER", "entityId", "123",
                                "values", Map.of("taxNo", "T", "grade", "Z")))))
                .andReturn().getResponse().getContentAsString());
        assertThat(badOption.path("code").asText()).isEqualTo("A0400");

        data(delete("/api/v1/crm/custom-fields/" + defId)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        JsonNode afterDisable = data(get("/api/v1/crm/custom-fields")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("entityType", "CUSTOMER"));
        assertThat(afterDisable.size()).isEqualTo(1);

        JsonNode otherTenant = data(get("/api/v1/crm/custom-fields")
                .header("X-Tenant-Id", OTHER_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", 9002));
        assertThat(otherTenant.size()).isZero();
    }

    @Test
    void printTemplateRenderAndIsolation() throws Exception {
        long tenant = 7004L;
        String templateId = data(post("/api/v1/crm/print-templates")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("bizType", "SALES_CONTRACT", "code", "default",
                        "name", "销售合同默认模板",
                        "content", "<h1>{{customer}}</h1><p>{{amount}}</p>")))).asText();

        JsonNode duplicate = read(mvc.perform(post("/api/v1/crm/print-templates")
                        .header("X-Tenant-Id", tenant)
                        .header("X-Tenant-Isolation", "SHARED")
                        .header("X-User-Id", USER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("bizType", "SALES_CONTRACT", "code", "default",
                                "name", "重复模板", "content", "x"))))
                .andReturn().getResponse().getContentAsString());
        assertThat(duplicate.path("code").asText()).isEqualTo("A0409");

        JsonNode rendered = data(post("/api/v1/crm/print-templates/" + templateId + "/render")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("data", Map.of(
                        "customer", "<script>alert(1)</script>")))));
        assertThat(rendered.path("content").asText())
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(rendered.path("content").asText()).doesNotContain("<script>");
        assertThat(rendered.path("missingKeys").get(0).asText()).isEqualTo("amount");

        JsonNode list = data(get("/api/v1/crm/print-templates")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("bizType", "SALES_CONTRACT"));
        assertThat(list.size()).isEqualTo(1);

        data(delete("/api/v1/crm/print-templates/" + templateId)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        JsonNode afterDisable = data(get("/api/v1/crm/print-templates")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        assertThat(afterDisable.size()).isZero();

        JsonNode otherTenant = data(get("/api/v1/crm/print-templates")
                .header("X-Tenant-Id", OTHER_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", 9002));
        assertThat(otherTenant.size()).isZero();
    }

    @Test
    void recycleBinListRestoreAndPurge() throws Exception {
        long tenant = 7005L;
        String customerId = data(post("/api/v1/crm/customers")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "回收客户")))).asText();
        data(post("/api/v1/crm/customers/" + customerId + "/contacts")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "联系人 R"))));

        data(delete("/api/v1/crm/customers/" + customerId)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        JsonNode trash = data(get("/api/v1/crm/recycle-bin")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("entity", "customers")
                .param("keyword", "回收"));
        assertThat(trash.path("total").asLong()).isEqualTo(1);
        assertThat(trash.path("records").get(0).path("id").asText()).isEqualTo(customerId);

        data(post("/api/v1/crm/recycle-bin/customers/" + customerId + "/restore")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        JsonNode restored = data(get("/api/v1/crm/customers")
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .param("keyword", "回收"));
        assertThat(restored.path("total").asLong()).isEqualTo(1);

        data(delete("/api/v1/crm/customers/" + customerId)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));
        data(delete("/api/v1/crm/recycle-bin/customers/" + customerId)
                .header("X-Tenant-Id", tenant)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER));

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        Integer customers = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_customer WHERE tenant_id = ? AND id = ?",
                Integer.class, tenant, Long.parseLong(customerId));
        Integer contacts = shared.queryForObject(
                "SELECT COUNT(*) FROM crm_contact WHERE tenant_id = ? AND customer_id = ?",
                Integer.class, tenant, Long.parseLong(customerId));
        assertThat(customers).isZero();
        assertThat(contacts).isZero();
    }

    @Test
    void schemaTenantDryRunApplyBackupAndRestore() throws Exception {
        JsonNode dryRun = read(mvc.perform(post("/internal/service-migration/upgrade")
                        .header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(dryRun.path("code").asText()).isEqualTo("0000");
        assertThat(dryRun.path("data").path("dryRun").asBoolean()).isTrue();
        assertThat(dryRun.path("data").path("schemaExisted").asBoolean()).isFalse();

        JsonNode applied = read(mvc.perform(post("/internal/service-migration/upgrade")
                        .param("apply", "true")
                        .header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(applied.path("code").asText()).isEqualTo("0000");
        assertThat(applied.path("data").path("success").asBoolean()).isTrue();
        assertThat(applied.path("data").path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_crm");

        JsonNode status = read(mvc.perform(get("/internal/service-migration/status")
                        .header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA"))
                .andReturn().getResponse().getContentAsString());
        assertThat(status.path("data").path("currentVersion").asText())
                .isEqualTo(status.path("data").path("latestVersion").asText());

        String first = data(post("/api/v1/crm/customers")
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "SCHEMA 客户一")))).asText();

        String backup = data(post("/internal/service-migration/backup")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")).asText();
        assertThat(backup).startsWith("tenant_" + SCHEMA_TENANT + "_crm__bak_");

        data(post("/api/v1/crm/customers")
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "SCHEMA 客户二"))));

        JsonNode restored = read(mvc.perform(post("/internal/service-migration/restore")
                        .header("X-Internal-Token", TOKEN)
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("backup", backup))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(restored.path("code").asText()).isEqualTo("0000");

        JsonNode page = read(mvc.perform(get("/api/v1/crm/customers")
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA")
                        .header("X-User-Id", USER))
                .andReturn().getResponse().getContentAsString());
        assertThat(page.path("data").path("total").asLong()).isEqualTo(1);
        assertThat(page.path("data").path("records").get(0).path("id").asText())
                .isEqualTo(first);
    }

    @Test
    void workLogReportsIntentCustomers() throws Exception {
        String customerId = data(post("/api/v1/crm/customers")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "name", "意向客户",
                        "level", "A",
                        "intentLevel", "HIGH")))).asText();

        data(post("/api/v1/crm/follow-ups")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .header("X-User-Roles", "R_SUPER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "customerId", customerId,
                        "type", "VISIT",
                        "content", "上门拜访"))));

        JsonNode report = data(get("/api/v1/crm/work-logs")
                .header("X-Tenant-Id", SHARED_TENANT)
                .header("X-Tenant-Isolation", "SHARED")
                .header("X-User-Id", USER)
                .header("X-User-Roles", "R_SUPER")
                .param("date", java.time.LocalDate.now().toString()));

        assertThat(report.path("summary").path("followUpCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(report.path("summary").path("visitCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(report.path("summary").path("customerCount").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(report.path("summary").path("highIntentCustomerCount").asLong())
                .isGreaterThanOrEqualTo(1);
        assertThat(report.path("records").path("records").toString())
                .contains("上门拜访").contains("HIGH");
    }

    @Test
    void missingTenantHeaderAndBadInternalTokenAreRejected() throws Exception {
        mvc.perform(get("/api/v1/crm/customers"))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/internal/service-migration/upgrade")
                        .header("X-Internal-Token", "wrong")
                        .header("X-Tenant-Id", SCHEMA_TENANT)
                        .header("X-Tenant-Isolation", "SCHEMA"))
                .andExpect(status().isUnauthorized());
    }

    private String body(Map<String, ?> body) {
        return json.writeValueAsString(body);
    }

    private JsonNode data(MockHttpServletRequestBuilder builder) throws Exception {
        String response = mvc.perform(builder)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = read(response);
        assertThat(node.path("code").asText()).isEqualTo("0000");
        return node.path("data");
    }

    private JsonNode read(String response) {
        return json.readTree(response);
    }
}
