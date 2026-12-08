package com.huagong.erp.identity.tenant;

import com.huagong.erp.identity.TenantDescriptor;
import com.huagong.erp.identity.TenantRepository;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MySQL integration coverage for schema upgrades, retry/pause behaviour and
 * SHARED-to-SCHEMA data migration. Uses a disposable MySQL container and the
 * real Flyway migration set; no developer or production database is touched.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TenantMigrationTest {

    /** Latest monolith migration copied into db/tenant-migration. */
    private static final String LATEST_VERSION = latestVersion();
    private static final int APPLIED_SINCE_84 = migrationsAfter(84);

    private static String latestVersion() {
        return String.valueOf(migrationVersions().stream().mapToInt(Integer::intValue).max()
                .orElseThrow());
    }

    private static int migrationsAfter(int version) {
        return (int) migrationVersions().stream().filter(value -> value > version).count();
    }

    private static java.util.List<Integer> migrationVersions() {
        try {
            org.springframework.core.io.Resource[] resources =
                    new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
                            .getResources("classpath*:db/tenant-migration/V*__*.sql");
            java.util.List<Integer> versions = new java.util.ArrayList<>();
            for (org.springframework.core.io.Resource resource : resources) {
                String name = resource.getFilename();
                java.util.regex.Matcher matcher = java.util.regex.Pattern
                        .compile("^V(\\d+)__").matcher(name == null ? "" : name);
                if (matcher.find()) {
                    versions.add(Integer.parseInt(matcher.group(1)));
                }
            }
            if (versions.isEmpty()) {
                throw new IllegalStateException("no tenant migrations found");
            }
            return versions;
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("cannot scan tenant migrations", ex);
        }
    }

    private static final String PASSWORD = "Admin@123";
    private static final String PASSWORD_HASH =
            "$2b$10$Rf.IAyniqjFzEYs224FXB.874.MLJeZcADgCIa5YaY.1hDUrSHrcS";

    private static final long UPG_TENANT = 9201L;
    private static final long FAIL_TENANT = 9202L;
    private static final long CURRENT_TENANT = 9203L;
    private static final long ALL_TENANT = 9204L;

    private static final long DRY_RUN_TENANT = 9101L;
    private static final long APPLY_TENANT = 9102L;
    private static final long ROLLBACK_TENANT = 9103L;
    private static final long API_TENANT = 9104L;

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

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> jdbcUrl("control"));
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.sql.init.mode", () -> "never");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("identity.tenant-db.url-template", () -> jdbcUrl("%s"));
        registry.add("identity.tenant-db.username", MYSQL::getUsername);
        registry.add("identity.tenant-db.password", MYSQL::getPassword);
        registry.add("identity.provisioning.enabled", () -> "false");
        registry.add("identity.migration.upgrade-enabled", () -> "true");
        registry.add("identity.migration.shared-enabled", () -> "true");
        registry.add("identity.migration.shared-apply-enabled", () -> "true");
        registry.add("identity.native-auth-enabled", () -> "true");
        registry.add("identity.redis-enabled", () -> "false");
    }

    @BeforeAll
    static void prepareDatabase() throws Exception {
        grantTenantSchemaDdl();
        Flyway.configure()
                .dataSource(jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/tenant-migration")
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword())) {
            seedLegacyTenant(connection, DRY_RUN_TENANT, "legacy1");
            seedLegacyTenant(connection, APPLY_TENANT, "legacy2");
            seedLegacyTenant(connection, ROLLBACK_TENANT, "legacy3");
            seedLegacyTenant(connection, API_TENANT, "legacy4");
            createSchemaTenant(connection, UPG_TENANT, "upco", "84", false);
            createSchemaTenant(connection, FAIL_TENANT, "failco", "84", true);
            createSchemaTenant(connection, CURRENT_TENANT, "currentco", LATEST_VERSION, false);
            createSchemaTenant(connection, ALL_TENANT, "allco", "84", false);
        }
    }

    private static void grantTenantSchemaDdl() throws Exception {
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

    private static void seedLegacyTenant(Connection connection, long tenantId, String code)
            throws Exception {
        try (PreparedStatement tenant = connection.prepareStatement(
                "INSERT INTO sys_tenant (id, code, name, status, isolation_mode) "
                        + "VALUES (?, ?, ?, 1, 'SHARED')")) {
            tenant.setLong(1, tenantId);
            tenant.setString(2, code);
            tenant.setString(3, "Legacy " + code);
            tenant.executeUpdate();
        }
        try (PreparedStatement user = connection.prepareStatement(
                "INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, status) "
                        + "VALUES (?, ?, ?, ?, 'Legacy Admin', 1)")) {
            user.setLong(1, tenantId + 100);
            user.setLong(2, tenantId);
            user.setString(3, "legacy_user_" + tenantId);
            user.setString(4, PASSWORD_HASH);
            user.executeUpdate();
        }
        exec(connection, "INSERT INTO sys_role (id, tenant_id, code, name, data_scope, sort, status) "
                + "VALUES (" + (tenantId + 101) + ", " + tenantId + ", 'R_SUPER', '超级管理员', 'ALL', 1, 1)");
        exec(connection, "INSERT INTO sys_user_role (tenant_id, user_id, role_id) VALUES ("
                + tenantId + ", " + (tenantId + 100) + ", " + (tenantId + 101) + ")");
        exec(connection, "INSERT INTO sys_menu (id, tenant_id, parent_id, route_name, title, type, "
                + "path, component, sort, visible, keep_alive, constant, status) VALUES ("
                + (tenantId + 102) + ", " + tenantId + ", 0, 'legacy_" + tenantId
                + "', 'Legacy', 'C', '/legacy', '', 1, 1, 1, 0, 1)");
        exec(connection, "INSERT INTO sys_role_menu (tenant_id, role_id, menu_id) VALUES ("
                + tenantId + ", " + (tenantId + 101) + ", " + (tenantId + 102) + ")");
        exec(connection, "INSERT INTO sys_company (id, tenant_id, code, name, sort, status, is_default) "
                + "VALUES (" + (tenantId + 103) + ", " + tenantId + ", 'default', 'Legacy Co', 0, 1, 1)");
        exec(connection, "INSERT INTO sys_user_company (tenant_id, user_id, company_id) VALUES ("
                + tenantId + ", " + (tenantId + 100) + ", " + (tenantId + 103) + ")");
        exec(connection, "INSERT INTO crm_customer (id, tenant_id, code, name, type, status, credit_limit) "
                + "VALUES (" + (tenantId + 104) + ", " + tenantId + ", 'C" + tenantId
                + "', 'Legacy Customer', 'COMPANY', 1, 12345.6700)");
        exec(connection, "INSERT INTO sal_contract (id, tenant_id, code, customer_id, title, total_amount) "
                + "VALUES (" + (tenantId + 105) + ", " + tenantId + ", 'HT" + tenantId
                + "', " + (tenantId + 104) + ", 'Legacy Contract', 5000.0000)");
    }

    private static void createSchemaTenant(Connection connection, long tenantId, String code,
                                           String targetVersion, boolean breakNextMigration)
            throws Exception {
        String schema = "tenant_" + tenantId;
        exec(connection, "CREATE DATABASE `" + schema
                + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        Flyway.configure()
                .dataSource(jdbcUrl(schema), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/tenant-migration")
                .target(MigrationVersion.fromVersion(targetVersion))
                .load()
                .migrate();
        if (breakNextMigration) {
            exec(connection, "ALTER TABLE `" + schema + "`.`sys_tenant` "
                    + "ADD COLUMN `isolation_mode` VARCHAR(20) NOT NULL DEFAULT 'SHARED'");
            exec(connection, "ALTER TABLE `" + schema + "`.`sys_tenant` "
                    + "ADD COLUMN `db_name` VARCHAR(64) NULL");
            exec(connection, "ALTER TABLE `" + schema + "`.`sys_tenant` "
                    + "ADD COLUMN `db_secret_ref` VARCHAR(128) NULL");
        }
        try (PreparedStatement tenant = connection.prepareStatement(
                "INSERT INTO sys_tenant (id, code, name, status, isolation_mode, db_name) "
                        + "VALUES (?, ?, ?, 1, 'SCHEMA', ?)")) {
            tenant.setLong(1, tenantId);
            tenant.setString(2, code);
            tenant.setString(3, "Schema " + code);
            tenant.setString(4, schema);
            tenant.executeUpdate();
        }
    }

    private static void exec(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TenantUpgradeService upgradeService;

    @Autowired
    private TenantSharedMigrationService sharedMigrationService;

    @Autowired
    private TenantRepository tenants;

    @Autowired
    private TenantMigrationLedger ledger;

    @Autowired
    private TenantSchemaAdmin schemaAdmin;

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
    void upgradeRecordsVersionAndSkipsWhenCurrent() {
        TenantUpgradeResult first = upgradeService.upgradeOne("upco", false);

        assertThat(first.status()).isEqualTo(TenantUpgradeResult.UPGRADED);
        assertThat(first.fromVersion()).isEqualTo("84");
        assertThat(first.toVersion()).isEqualTo(LATEST_VERSION);
        assertThat(first.applied()).isEqualTo(APPLIED_SINCE_84);

        TenantMigrationRecord record = ledger.find(UPG_TENANT).orElseThrow();
        assertThat(record.status()).isEqualTo(TenantMigrationRecord.SUCCESS);
        assertThat(record.currentVersion()).isEqualTo(LATEST_VERSION);
        assertThat(record.targetVersion()).isEqualTo(LATEST_VERSION);
        assertThat(record.attempts()).isEqualTo(1);
        assertThat(record.pausedByMigration()).isFalse();
        assertThat(tenants.findByCode("upco").orElseThrow().status()).isEqualTo(1);

        TenantUpgradeResult second = upgradeService.upgradeOne("upco", false);
        assertThat(second.status()).isEqualTo(TenantUpgradeResult.SKIPPED);
        assertThat(ledger.find(UPG_TENANT).orElseThrow().attempts()).isEqualTo(2);

        TenantMigrationStatusView status = upgradeService.status("upco");
        assertThat(status.liveVersion()).isEqualTo(LATEST_VERSION);
        assertThat(status.livePending()).isZero();
        assertThat(status.ledgerStatus()).isEqualTo(TenantMigrationRecord.SUCCESS);
    }

    @Test
    void failedUpgradePausesTenantAndRetryWithRepairResumes() {
        assertThatThrownBy(() -> upgradeService.upgradeOne("failco", false))
                .isInstanceOf(TenantProvisioningException.class);

        TenantDescriptor paused = tenants.findByCode("failco").orElseThrow();
        assertThat(paused.status()).isZero();
        TenantMigrationRecord failed = ledger.find(FAIL_TENANT).orElseThrow();
        assertThat(failed.status()).isEqualTo(TenantMigrationRecord.FAILED);
        assertThat(failed.pausedByMigration()).isTrue();
        assertThat(failed.attempts()).isEqualTo(1);
        assertThat(failed.lastError()).isNotBlank();

        JsonNode blocked = post("/api/v1/auth/login",
                Map.of("userName", "admin", "password", PASSWORD, "tenantCode", "failco"));
        assertThat(blocked.path("code").asText()).isEqualTo("A0403");

        // A second failed attempt must keep the pause flag so a later
        // successful retry can still reactivate the tenant.
        assertThatThrownBy(() -> upgradeService.upgradeOne("failco", false))
                .isInstanceOf(TenantProvisioningException.class);
        TenantMigrationRecord failedAgain = ledger.find(FAIL_TENANT).orElseThrow();
        assertThat(failedAgain.status()).isEqualTo(TenantMigrationRecord.FAILED);
        assertThat(failedAgain.pausedByMigration()).isTrue();
        assertThat(failedAgain.attempts()).isEqualTo(2);
        assertThat(tenants.findByCode("failco").orElseThrow().status()).isZero();

        TenantDescriptor retry = dropBrokenColumnsAndReturn("failco", FAIL_TENANT);
        assertThat(retry.isolationMode()).isEqualTo("SCHEMA");

        TenantUpgradeResult recovered = upgradeService.upgradeOne("failco", true);
        assertThat(recovered.status()).isEqualTo(TenantUpgradeResult.UPGRADED);
        assertThat(tenants.findByCode("failco").orElseThrow().status()).isEqualTo(1);
        TenantMigrationRecord success = ledger.find(FAIL_TENANT).orElseThrow();
        assertThat(success.status()).isEqualTo(TenantMigrationRecord.SUCCESS);
        assertThat(success.pausedByMigration()).isFalse();
        assertThat(success.currentVersion()).isEqualTo(LATEST_VERSION);
    }

    private TenantDescriptor dropBrokenColumnsAndReturn(String code, long tenantId) {
        JdbcTemplate jdbc = tenantJdbc("tenant_" + tenantId);
        jdbc.execute("ALTER TABLE sys_tenant DROP COLUMN isolation_mode");
        jdbc.execute("ALTER TABLE sys_tenant DROP COLUMN db_name");
        jdbc.execute("ALTER TABLE sys_tenant DROP COLUMN db_secret_ref");
        return tenants.findByCode(code).orElseThrow();
    }

    @Test
    void upgradeAllCanBeFilteredAndSkipsCurrentVersion() {
        TenantUpgradeResult.Run run = upgradeService.upgradeAll(
                List.of("allco", "currentco"), false);

        assertThat(run.total()).isEqualTo(2);
        assertThat(run.upgraded()).isEqualTo(1);
        assertThat(run.skipped()).isEqualTo(1);
        assertThat(run.failed()).isZero();
        assertThat(ledger.find(ALL_TENANT).orElseThrow().currentVersion()).isEqualTo(LATEST_VERSION);
        assertThat(ledger.find(CURRENT_TENANT).orElseThrow().currentVersion()).isEqualTo(LATEST_VERSION);

        // A bad code does not abort the rest of the batch (resumable job).
        TenantUpgradeResult.Run withMissing = upgradeService.upgradeAll(
                List.of("does_not_exist", "currentco"), false);
        assertThat(withMissing.total()).isEqualTo(2);
        assertThat(withMissing.failed()).isEqualTo(1);
        assertThat(withMissing.skipped()).isEqualTo(1);
        assertThat(withMissing.results())
                .anyMatch(result -> result.code().equals("does_not_exist")
                        && result.status().equals(TenantUpgradeResult.FAILED));
    }

    @Test
    void sharedDryRunReportsDataWithoutChangingAnything() {
        SharedMigrationReport report = sharedMigrationService.dryRun("legacy1");

        assertThat(report.dryRun()).isTrue();
        assertThat(report.success()).isTrue();
        assertThat(report.message()).contains("未执行");
        assertThat(report.sourceVersion()).isEqualTo(LATEST_VERSION);
        assertThat(report.targetVersion()).isEqualTo(LATEST_VERSION);
        assertThat(report.targetSchema()).isEqualTo("tenant_" + DRY_RUN_TENANT);
        assertThat(report.tables()).isGreaterThan(50);
        assertThat(report.sourceRows()).isGreaterThanOrEqualTo(9);
        assertThat(report.sourceAmount()).isGreaterThan(BigDecimal.ZERO);
        assertThat(report.checks()).isNotEmpty();

        TenantDescriptor tenant = tenants.findByCode("legacy1").orElseThrow();
        assertThat(tenant.isolationMode()).isEqualTo("SHARED");
        assertThat(tenant.dbName()).isNull();
        assertThat(tenant.status()).isEqualTo(1);
        assertThat(schemaAdmin.schemaExists("tenant_" + DRY_RUN_TENANT)).isFalse();
    }

    @Test
    void sharedMigrationCopiesDataVerifiesAndSwitches() {
        SharedMigrationReport report = sharedMigrationService.apply("legacy2");

        assertThat(report.dryRun()).isFalse();
        assertThat(report.success()).isTrue();
        assertThat(report.sourceRows()).isEqualTo(report.targetRows());
        assertThat(report.sourceAmount()).isEqualByComparingTo(report.targetAmount());

        TenantDescriptor tenant = tenants.findByCode("legacy2").orElseThrow();
        assertThat(tenant.isolationMode()).isEqualTo("SCHEMA");
        assertThat(tenant.dbName()).isEqualTo("tenant_" + APPLY_TENANT);
        assertThat(tenant.status()).isEqualTo(1);
        assertThat(ledger.find(APPLY_TENANT).orElseThrow().status())
                .isEqualTo(TenantMigrationRecord.SUCCESS);

        JdbcTemplate target = tenantJdbc("tenant_" + APPLY_TENANT);
        assertThat(target.queryForObject("SELECT COUNT(*) FROM sys_user WHERE tenant_id = ?",
                Integer.class, APPLY_TENANT)).isEqualTo(1);
        assertThat(target.queryForObject(
                "SELECT username FROM sys_user WHERE tenant_id = ?", String.class, APPLY_TENANT))
                .isEqualTo("legacy_user_" + APPLY_TENANT);
        assertThat(target.queryForObject(
                "SELECT COUNT(*) FROM crm_customer WHERE tenant_id = ?", Integer.class, APPLY_TENANT))
                .isEqualTo(1);
        assertThat(target.queryForObject(
                "SELECT credit_limit FROM crm_customer WHERE tenant_id = ?",
                BigDecimal.class, APPLY_TENANT)).isEqualByComparingTo("12345.6700");
        assertThat(target.queryForObject(
                "SELECT COUNT(*) FROM sal_contract WHERE tenant_id = ?", Integer.class, APPLY_TENANT))
                .isEqualTo(1);

        // Shared copy remains untouched.
        JdbcTemplate source = tenantJdbc("control");
        assertThat(source.queryForObject(
                "SELECT COUNT(*) FROM crm_customer WHERE tenant_id = ?", Integer.class, APPLY_TENANT))
                .isEqualTo(1);

        // Login now routes to the new schema.
        JsonNode login = post("/api/v1/auth/login", Map.of(
                "userName", "legacy_user_" + APPLY_TENANT,
                "password", PASSWORD,
                "tenantCode", "legacy2"));
        assertThat(login.path("code").asText()).isEqualTo("0000");
        assertThat(login.path("data").path("token").asText()).isNotBlank();
    }

    @Test
    void sharedMigrationRollsBackToSharedWhenSchemaMismatchIsDetected() {
        JdbcTemplate control = tenantJdbc("control");
        control.execute("CREATE TABLE legacy_extra_tmp (id BIGINT PRIMARY KEY, tenant_id BIGINT)");
        try {
            assertThatThrownBy(() -> sharedMigrationService.apply("legacy3"))
                    .isInstanceOf(TenantProvisioningException.class)
                    .hasMessageContaining("回滚");

            TenantDescriptor tenant = tenants.findByCode("legacy3").orElseThrow();
            assertThat(tenant.isolationMode()).isEqualTo("SHARED");
            assertThat(tenant.dbName()).isNull();
            assertThat(tenant.status()).isEqualTo(1);
            assertThat(schemaAdmin.schemaExists("tenant_" + ROLLBACK_TENANT)).isFalse();
            assertThat(ledger.find(ROLLBACK_TENANT).orElseThrow().status())
                    .isEqualTo(TenantMigrationRecord.FAILED);
            assertThat(control.queryForObject(
                    "SELECT COUNT(*) FROM crm_customer WHERE tenant_id = ?",
                    Integer.class, ROLLBACK_TENANT)).isEqualTo(1);
        } finally {
            control.execute("DROP TABLE IF EXISTS legacy_extra_tmp");
        }
    }

    @Test
    void adminApiRequiresTokenAndDefaultsToDryRun() {
        client.get().uri("/internal/tenants/migrations")
                .exchange()
                .expectStatus().isUnauthorized();

        JsonNode statuses = get("/internal/tenants/migrations", "test-internal-token");
        assertThat(statuses.path("code").asText()).isEqualTo("0000");
        assertThat(statuses.path("data").isArray()).isTrue();

        JsonNode status = get("/internal/tenants/upco/migration", "test-internal-token");
        assertThat(status.path("code").asText()).isEqualTo("0000");
        assertThat(status.path("data").path("isolationMode").asText()).isEqualTo("SCHEMA");

        JsonNode dryRun = post("/internal/tenants/legacy4/shared-migration",
                Map.of(), "test-internal-token");
        assertThat(dryRun.path("code").asText()).isEqualTo("0000");
        assertThat(dryRun.path("data").path("dryRun").asBoolean()).isTrue();
        assertThat(schemaAdmin.schemaExists("tenant_" + API_TENANT)).isFalse();

        JsonNode upgrade = post("/internal/tenants/currentco/upgrade",
                Map.of(), "test-internal-token");
        assertThat(upgrade.path("code").asText()).isEqualTo("0000");
        assertThat(upgrade.path("data").path("status").asText()).isEqualTo("SKIPPED");
    }

    private JdbcTemplate tenantJdbc(String schema) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                jdbcUrl(schema), MYSQL.getUsername(), MYSQL.getPassword());
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
        return new JdbcTemplate(dataSource);
    }

    private JsonNode get(String path, String token) {
        String body = client.get().uri(path)
                .header("X-Internal-Token", token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        return read(body);
    }

    private JsonNode post(String path, Map<String, Object> body) {
        return post(path, body, null);
    }

    private JsonNode post(String path, Map<String, Object> body, String token) {
        var request = client.post().uri(path)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON);
        if (token != null) {
            request = request.header("X-Internal-Token", token);
        }
        String response = request.bodyValue(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        return read(response);
    }

    private JsonNode read(String response) {
        try {
            return objectMapper.readTree(response);
        } catch (Exception ex) {
            throw new IllegalStateException("cannot parse response: " + response, ex);
        }
    }
}
