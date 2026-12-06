package com.huagong.erp.quality;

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

import java.time.LocalDate;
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
class QualityApiTest {

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7801L;
    private static final long OTHER_TENANT = 7802L;
    private static final long SCHEMA_TENANT = 7811L;
    private static final long USER = 9801L;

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
        registry.add("service.tenant.service-name", () -> "quality");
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
    void inspectionCoaMsdsAndHazardCredentials() throws Exception {
        String lotId = data(auth(post("/api/v1/quality/inspections"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("inspectionType", "INCOMING",
                        "productId", 3001, "productName", "环氧树脂",
                        "batchNo", "B-001", "supplierId", 6001, "quantity", 100))))
                .asText();
        data(auth(put("/api/v1/quality/inspections/" + lotId + "/items"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("conclusion", "来料检验",
                        "items", List.of(Map.of("itemName", "外观", "standard", "无色",
                                "resultValue", "无色", "conclusion", "PASS"))))));
        data(auth(post("/api/v1/quality/inspections/" + lotId + "/complete")));
        JsonNode lot = data(auth(get("/api/v1/quality/inspections/" + lotId)));
        assertThat(lot.path("status").asText()).isEqualTo("PASSED");
        assertThat(lot.path("items").size()).isEqualTo(1);

        String coaId = data(auth(post("/api/v1/quality/coas"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("lotId", lotId, "code", "COA-1",
                        "content", "{\"appearance\":\"无色\"}")))).asText();
        data(auth(post("/api/v1/quality/coas/" + coaId + "/issue")));
        JsonNode coa = data(auth(get("/api/v1/quality/coas/" + coaId)));
        assertThat(coa.path("status").asText()).isEqualTo("ISSUED");
        assertThat(coa.path("issuedAt").asText()).isNotBlank();

        String failedLot = data(auth(post("/api/v1/quality/inspections"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("inspectionType", "PROCESS",
                        "productName", "环氧树脂", "batchNo", "B-002",
                        "quantity", 50)))).asText();
        data(auth(put("/api/v1/quality/inspections/" + failedLot + "/items"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("items", List.of(Map.of("itemName", "粘度",
                        "resultValue", "超标", "conclusion", "FAIL"))))));
        data(auth(post("/api/v1/quality/inspections/" + failedLot + "/complete")));
        JsonNode failed = data(auth(get("/api/v1/quality/inspections/" + failedLot)));
        assertThat(failed.path("status").asText()).isEqualTo("FAILED");
        JsonNode coaRejected = raw(auth(post("/api/v1/quality/coas"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("lotId", failedLot, "code", "COA-2",
                        "content", "{}"))));
        assertThat(coaRejected.path("code").asText()).isEqualTo("A0409");

        String msdsId = data(auth(post("/api/v1/quality/msds"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 3001, "productName", "环氧树脂",
                        "version", "1.0", "content", "MSDS 内容")))).asText();
        data(auth(post("/api/v1/quality/msds/" + msdsId + "/publish")));
        JsonNode msds = data(auth(get("/api/v1/quality/msds"))
                .param("keyword", "环氧树脂"));
        assertThat(msds.path("records").get(0).path("status").asText())
                .isEqualTo("PUBLISHED");

        String expiringLicense = "HW-" + System.nanoTime();
        data(auth(post("/api/v1/quality/hazard-credentials"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("holderName", "华工化工",
                        "credentialType", "危化品经营许可证",
                        "licenseNo", expiringLicense,
                        "validFrom", LocalDate.now().minusDays(100).toString(),
                        "validTo", LocalDate.now().plusDays(10).toString()))));
        data(auth(post("/api/v1/quality/hazard-credentials"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("holderName", "华工化工",
                        "credentialType", "安全生产许可证",
                        "licenseNo", "HW-" + System.nanoTime(),
                        "validTo", LocalDate.now().plusDays(365).toString()))));
        JsonNode expiring = data(auth(get("/api/v1/quality/hazard-credentials")
                .param("expiringDays", "30")));
        assertThat(expiring.path("total").asLong()).isEqualTo(1);
        assertThat(expiring.path("records").get(0).path("licenseNo").asText())
                .isEqualTo(expiringLicense);
        assertThat(expiring.path("records").get(0).path("daysRemaining").asLong())
                .isEqualTo(10);
        assertThat(expiring.path("records").get(0).path("expiring").asBoolean()).isTrue();

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM quality_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("inspection.created", "inspection.completed",
                "coa.created", "coa.issued", "msds.created", "msds.published",
                "hazard_credential.created");

        JsonNode other = data(auth(get("/api/v1/quality/inspections"),
                OTHER_TENANT, "SHARED", 9802L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationOpensQualitySchema() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_quality");

        String lotId = data(auth(post("/api/v1/quality/inspections"),
                SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("inspectionType", "OUTGOING",
                        "productName", "成品 A", "quantity", 10)))).asText();
        JsonNode page = data(auth(get("/api/v1/quality/inspections"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(page.path("total").asLong()).isEqualTo(1);
        assertThat(page.path("records").get(0).path("id").asText()).isEqualTo(lotId);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/quality/inspections"))
                .andExpect(status().isUnauthorized());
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
