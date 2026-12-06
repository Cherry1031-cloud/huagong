package com.huagong.erp.hr;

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
class HrApiTest {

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
        registry.add("service.tenant.service-name", () -> "hr");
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
    void employeeLeaveAttendancePayrollAndCommission() throws Exception {
        String employeeId = data(auth(post("/api/v1/hr/employees"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "张三", "userId", USER,
                        "hireDate", "2026-01-01")))).asText();
        data(auth(post("/api/v1/hr/employees/" + employeeId + "/contracts"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("contractNo", "HT-001", "startDate", "2026-01-01",
                        "endDate", "2029-01-01"))));
        data(auth(post("/api/v1/hr/employees/" + employeeId + "/changes"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("changeType", "TRANSFER", "effectiveDate", "2026-06-01",
                        "toDeptId", 2))));
        JsonNode employees = data(auth(get("/api/v1/hr/employees")
                .param("keyword", "张三")));
        assertThat(employees.path("records").get(0).path("deptId").asText()).isEqualTo("2");

        JsonNode leaveTypes = data(auth(get("/api/v1/hr/leave-types")));
        assertThat(leaveTypes.size()).isEqualTo(4);
        String leaveTypeId = leaveTypes.get(0).path("id").asText();
        String leaveId = data(auth(post("/api/v1/hr/leave"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("userId", USER, "typeId", leaveTypeId,
                        "startDate", "2026-12-10", "endDate", "2026-12-11",
                        "days", 2, "reason", "事假")))).asText();
        data(auth(post("/api/v1/hr/leave/" + leaveId + "/approve")));
        JsonNode leaves = data(auth(get("/api/v1/hr/leave").param("userId", String.valueOf(USER))));
        assertThat(leaves.path("records").get(0).path("status").asText()).isEqualTo("APPROVED");

        String attendanceId = data(auth(post("/api/v1/hr/attendance"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("period", "2026-12", "userId", USER,
                        "standardDays", 21.75, "attendanceDays", 20.75,
                        "absentDays", 1, "lateCount", 1)))).asText();
        assertThat(attendanceId).isNotBlank();

        String ruleId = data(auth(post("/api/v1/performance/commission-rules"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "默认提成", "minProfit", 0,
                        "maxProfit", 100000, "rate", 0.05)))).asText();
        assertThat(ruleId).isNotBlank();
        String commissionId = data(auth(post("/api/v1/performance/commissions"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("contractId", 9001, "contractCode", "HT-9001",
                        "userId", USER, "grossProfit", 20000, "period", "2026-12")))).asText();
        data(auth(post("/api/v1/performance/commissions/" + commissionId + "/pay")));
        JsonNode commissions = data(auth(get("/api/v1/performance/commissions")
                .param("userId", String.valueOf(USER))));
        assertDecimal(commissions.path("records").get(0).path("amount"), "1000");

        data(auth(post("/api/v1/performance/salary-configs"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("userId", USER, "baseSalary", 10000,
                        "socialBase", 0, "socialRate", 0, "fundBase", 0, "fundRate", 0))));
        data(auth(post("/api/v1/performance/payrolls/generate")
                .param("period", "2026-12")));
        JsonNode payrolls = data(auth(get("/api/v1/performance/payrolls")
                .param("period", "2026-12")));
        assertThat(payrolls.path("total").asLong()).isEqualTo(1);
        JsonNode payroll = payrolls.path("records").get(0);
        assertThat(new BigDecimal(payroll.path("netAmount").asText()))
                .isGreaterThan(new BigDecimal("10000"));
        data(auth(post("/api/v1/performance/payrolls/" + payroll.path("id").asText() + "/pay")));

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM hr_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("employee.created", "leave.approved",
                "commission.paid", "payroll.generated", "payroll.paid");

        JsonNode other = data(auth(get("/api/v1/hr/employees"),
                OTHER_TENANT, "SHARED", 9802L));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void schemaTenantMigrationAndEmployee() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_hr");

        data(auth(post("/api/v1/hr/employees"), SCHEMA_TENANT, "SCHEMA", USER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("name", "租户员工"))));
        JsonNode employees = data(auth(get("/api/v1/hr/employees"),
                SCHEMA_TENANT, "SCHEMA", USER));
        assertThat(employees.path("total").asLong()).isEqualTo(1);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/hr/employees")).andExpect(status().isUnauthorized());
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
