package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDataSourceRegistry;
import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import com.huagong.erp.identity.auth.AuthException;
import com.huagong.erp.identity.auth.IdGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MySQL integration test for schema provisioning, routing, rollback,
 * backup and restore. Uses a disposable MySQL container; it never touches the
 * developer's or production database.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TenantSchemaProvisioningTest {

    private static final String LATEST_VERSION = latestVersion();

    private static String latestVersion() {
        try {
            org.springframework.core.io.Resource[] resources =
                    new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
                            .getResources("classpath*:db/tenant-migration/V*__*.sql");
            int max = 0;
            for (org.springframework.core.io.Resource resource : resources) {
                String name = resource.getFilename();
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("^V(\\d+)__").matcher(name == null ? "" : name);
                if (matcher.find()) {
                    max = Math.max(max, Integer.parseInt(matcher.group(1)));
                }
            }
            if (max == 0) {
                throw new IllegalStateException("no tenant migrations found");
            }
            return String.valueOf(max);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("cannot scan tenant migrations", ex);
        }
    }

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0")
            .withDatabaseName("control")
            .withUsername("tenant_test")
            .withPassword("tenant_test")
            .withCommand("--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_0900_ai_ci");

    /**
     * Testcontainers' init script runs as the application user, which cannot
     * grant itself instance-level DDL rights. Grant them over the container's
     * local root socket before the Spring context loads.
     */
    @BeforeAll
    static void grantTenantSchemaDdl() throws Exception {
        String sql = "GRANT ALL PRIVILEGES ON *.* TO 'tenant_test'@'%' "
                + "WITH GRANT OPTION; FLUSH PRIVILEGES;";
        var result = MYSQL.execInContainer(
                "mysql", "-uroot", "-p" + MYSQL.getPassword(), "-e", sql);
        if (result.getExitCode() != 0) {
            result = MYSQL.execInContainer("mysql", "-uroot", "-e", sql);
        }
        if (result.getExitCode() != 0) {
            throw new IllegalStateException("cannot grant tenant DDL: " + result.getStderr());
        }
    }

    static String jdbcUrl(String database) {
        return "jdbc:mysql://" + MYSQL.getHost() + ":" + MYSQL.getMappedPort(3306)
                + "/" + database
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                + "&allowPublicKeyRetrieval=true&useSSL=false";
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> jdbcUrl("control"));
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("spring.sql.init.schema-locations",
                () -> "classpath:tenant-control-schema.sql");
        registry.add("spring.sql.init.data-locations",
                () -> "classpath:tenant-control-data.sql");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("identity.tenant-db.url-template", () -> jdbcUrl("%s"));
        registry.add("identity.tenant-db.username", MYSQL::getUsername);
        registry.add("identity.tenant-db.password", MYSQL::getPassword);
        registry.add("identity.provisioning.enabled", () -> "true");
        registry.add("identity.native-auth-enabled", () -> "true");
        registry.add("identity.redis-enabled", () -> "false");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TenantProvisioningService provisioningService;

    @Autowired
    private TenantSchemaBackupService backupService;

    @Autowired
    private TenantRepository tenants;

    @Autowired
    private TenantDataSourceRegistry registry;

    @Autowired
    private TenantSchemaAdmin schemaAdmin;

    @Autowired
    private TenantDataSeeder seeder;

    @Autowired
    private TenantProvisioningProperties provisioningProperties;

    @Autowired
    private IdGenerator idGenerator;

    @Autowired
    private JdbcTemplate controlPlane;

    @Autowired
    private DataSource primaryDataSource;

    @Autowired
    private ObjectMapper objectMapper;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofMinutes(3))
                .build();
    }

    @Test
    void provisionsSchemaInitializesTenantAndRoutesLogin() {
        ProvisionedTenantView view = provisioningService.provision(
                request("acme", "Acme 公司", "acme_admin", "Acme@12345"));

        assertThat(view.isolationMode()).isEqualTo("SCHEMA");
        assertThat(view.dbName()).matches("tenant_\\d+");
        assertThat(view.migrationVersion()).isEqualTo(LATEST_VERSION);
        assertThat(view.tables()).isGreaterThan(50);

        TenantDescriptor tenant = tenants.findByCode("acme").orElseThrow();
        assertThat(tenant.id()).isEqualTo(view.id());
        assertThat(tenant.status()).isEqualTo(1);
        assertThat(tenant.isolationMode()).isEqualTo("SCHEMA");
        assertThat(tenant.dbName()).isEqualTo(view.dbName());

        JdbcTemplate schema = registry.jdbcFor(tenant);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_user")).isEqualTo(1);
        assertThat(schema.queryForObject("SELECT username FROM sys_user", String.class))
                .isEqualTo("acme_admin");
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_user WHERE username IN ('sales_mgr','sales01')"))
                .isZero();
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_menu")).isEqualTo(2);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_menu WHERE platform_only = 1")).isZero();
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_role")).isEqualTo(2);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_number_rule")).isEqualTo(1);
        assertThat(count(schema, "SELECT COUNT(*) FROM fin_account")).isEqualTo(2);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_dict_item")).isEqualTo(1);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_config")).isEqualTo(1);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_company")).isEqualTo(1);
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_company WHERE is_default = 1")).isEqualTo(1);
        assertThat(count(schema, """
                SELECT COUNT(*) FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id = u.id
                JOIN sys_role r ON r.id = ur.role_id
                WHERE r.code = 'R_SUPER'
                """)).isEqualTo(1);
        assertThat(schema.queryForObject(
                "SELECT version FROM flyway_schema_history WHERE success = 1 "
                        + "ORDER BY installed_rank DESC LIMIT 1", String.class))
                .isEqualTo(LATEST_VERSION);

        // Login proves TenantDataSourceRegistry routes to the new schema.
        JsonNode login = post("/api/v1/auth/login",
                Map.of("userName", "acme_admin", "password", "Acme@12345", "tenantCode", "acme"));
        assertThat(login.path("code").asText()).isEqualTo("0000");
        assertThat(login.path("data").path("token").asText()).isNotBlank();
        assertThat(count(schema, "SELECT COUNT(*) FROM sys_login_log")).isEqualTo(1);
    }


    @Test
    void provisionsDatabaseIsolationTenantAndRoutesToItsDatabase() {
        var view = provisioningService.provision(new ProvisionTenantRequest(
                "dbiso", "独立库租户", "db_admin", "Dbiso@12345", null, null, "DATABASE"));
        assertThat(view.isolationMode()).isEqualTo("DATABASE");
        TenantDescriptor tenant = tenants.findByCode("dbiso").orElseThrow();
        assertThat(tenant.isolationMode()).isEqualTo("DATABASE");
        JdbcTemplate tenantJdbc = registry.jdbcFor(tenant);
        Integer users = tenantJdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE tenant_id = ?", Integer.class, tenant.id());
        assertThat(users).isEqualTo(1);
    }

    @Test
    void sharedTenantKeepsPrimaryDataSourceAndCannotBeBackedUpPerTenant() {
        TenantDescriptor shared = tenants.findByCode("default").orElseThrow();

        assertThat(registry.forTenant(shared)).isSameAs(primaryDataSource);

        JsonNode login = post("/api/v1/auth/login",
                Map.of("userName", "admin", "password", "Admin@123"));
        assertThat(login.path("code").asText()).isEqualTo("0000");

        assertThatThrownBy(() -> backupService.backup("default"))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("SCHEMA");
    }

    @Test
    void backsUpAndRestoresTenantSchema() {
        provisioningService.provision(request("backupco", "备份租户", "backup_admin", "Backup@12345"));
        TenantDescriptor tenant = tenants.findByCode("backupco").orElseThrow();

        JdbcTemplate schema = registry.jdbcFor(tenant);
        schema.update("UPDATE sys_user SET real_name = 'before-backup' WHERE tenant_id = ?",
                tenant.id());

        TenantBackupView backup = backupService.backup("backupco");
        assertThat(backup.schema()).startsWith(tenant.dbName() + "__bak_");
        assertThat(backup.tables()).isGreaterThan(50);
        assertThat(backupService.list("backupco"))
                .extracting(TenantBackupView::schema)
                .contains(backup.schema());

        schema.update("UPDATE sys_user SET real_name = 'mutated' WHERE tenant_id = ?", tenant.id());

        backupService.restore("backupco", backup.schema());

        TenantDescriptor restoredTenant = tenants.findByCode("backupco").orElseThrow();
        assertThat(restoredTenant.status()).isEqualTo(1);
        JdbcTemplate restored = registry.jdbcFor(restoredTenant);
        assertThat(restored.queryForObject(
                "SELECT real_name FROM sys_user WHERE tenant_id = ?", String.class,
                restoredTenant.id())).isEqualTo("before-backup");
        assertThat(restored.queryForObject(
                "SELECT version FROM flyway_schema_history WHERE success = 1 "
                        + "ORDER BY installed_rank DESC LIMIT 1", String.class))
                .isEqualTo(LATEST_VERSION);
        String loginLogDdl = restored.queryForObject(
                "SHOW CREATE TABLE sys_login_log", (rs, rowNum) -> rs.getString(2));
        assertThat(loginLogDdl).contains("PARTITION BY");

        assertThatThrownBy(() -> backupService.restore("backupco", "tenant_999999"))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("不属于该租户");
    }


    @Test
    void backsUpAndRestoresDatabaseIsolationTenant() {
        provisioningService.provision(new ProvisionTenantRequest(
                "dbbak", "独立库备份租户", "dbbak_admin", "Dbbak@12345", null, null, "DATABASE"));
        TenantDescriptor tenant = tenants.findByCode("dbbak").orElseThrow();
        JdbcTemplate db = registry.jdbcFor(tenant);
        db.update("UPDATE sys_user SET real_name = 'db-before' WHERE tenant_id = ?", tenant.id());

        TenantBackupView backup = backupService.backup("dbbak");
        assertThat(backup.schema()).startsWith(tenant.dbName() + "__bak_");
        assertThat(backup.tables()).isGreaterThan(50);
        db.update("UPDATE sys_user SET real_name = 'db-mutated' WHERE tenant_id = ?", tenant.id());
        backupService.restore("dbbak", backup.schema());

        TenantDescriptor restored = tenants.findByCode("dbbak").orElseThrow();
        JdbcTemplate restoredDb = registry.jdbcFor(restored);
        assertThat(restoredDb.queryForObject(
                "SELECT real_name FROM sys_user WHERE tenant_id = ?", String.class,
                restored.id())).isEqualTo("db-before");
    }

    @Test
    void rollsBackSchemaAndControlRowWhenMigrationFails() {
        List<String> before = schemas();

        TenantSchemaMigrator failingMigrator = new TenantSchemaMigrator() {
            @Override
            public MigrationOutcome migrate(String schemaName) {
                throw new IllegalStateException("simulated migration failure");
            }

            @Override
            public SchemaState inspect(String schemaName) {
                throw new IllegalStateException("simulated migration failure");
            }

            @Override
            public void repair(String schemaName) {
                throw new IllegalStateException("simulated migration failure");
            }
        };
        TenantProvisioningService failing = new TenantProvisioningService(
                provisioningProperties, tenants, schemaAdmin, failingMigrator,
                seeder, registry, idGenerator);

        assertThatThrownBy(() -> failing.provision(
                request("brokenco", "失败租户", "broken_admin", "Broken@12345")))
                .isInstanceOf(TenantProvisioningException.class)
                .satisfies(ex -> assertThat(((TenantProvisioningException) ex).phase())
                        .isEqualTo("migrate"));

        assertThat(tenants.findByCode("brokenco")).isEmpty();
        assertThat(schemas()).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void rejectsDuplicateCodeAndWeakPasswordBeforeCreatingSchema() {
        provisioningService.provision(request("dupco", "重复租户", "dup_admin", "Dup@123456"));
        List<String> before = schemas();

        assertThatThrownBy(() -> provisioningService.provision(
                request("dupco", "另一个", "other_admin", "Other@12345")))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("已存在");

        assertThatThrownBy(() -> provisioningService.provision(
                request("weakco", "弱密码", "weak_admin", "short")))
                .isInstanceOf(AuthException.class)
                .hasMessageContaining("8-64");

        assertThat(tenants.findByCode("weakco")).isEmpty();
        assertThat(schemas()).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void internalEndpointRequiresTokenAndProvisionsWithToken() {
        client.post().uri("/internal/tenants/provision")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "code", "noauth",
                        "name", "无令牌",
                        "adminUsername", "noauth_admin",
                        "adminPassword", "Noauth@12345"))
                .exchange()
                .expectStatus().isUnauthorized();

        JsonNode response = post("/internal/tenants/provision",
                Map.of("code", "apico",
                        "name", "接口租户",
                        "adminUsername", "api_admin",
                        "adminPassword", "Api@123456"),
                "test-internal-token");
        assertThat(response.path("code").asText()).isEqualTo("0000");
        assertThat(response.path("data").path("dbName").asText()).matches("tenant_\\d+");
        assertThat(tenants.findByCode("apico")).isPresent();
    }

    private ProvisionTenantRequest request(String code, String name,
                                           String adminUsername, String adminPassword) {
        return new ProvisionTenantRequest(code, name, adminUsername, adminPassword, null, null, null);
    }

    private int count(JdbcTemplate jdbc, String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private List<String> schemas() {
        return controlPlane.queryForList("SELECT schema_name FROM information_schema.schemata",
                String.class);
    }

    private JsonNode post(String path, Map<String, Object> body) {
        return post(path, body, null);
    }

    private JsonNode post(String path, Map<String, Object> body, String internalToken) {
        var request = client.post().uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        if (internalToken != null) {
            request = request.header("X-Internal-Token", internalToken);
        }
        String response = request.bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        try {
            return objectMapper.readTree(response);
        } catch (Exception ex) {
            throw new IllegalStateException("cannot parse response: " + response, ex);
        }
    }
}
