package com.huagong.erp.approval;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@Import(ApprovalApiTest.FakeRoleMembers.class)
class ApprovalApiTest {

    @TestConfiguration
    static class FakeRoleMembers {
        static final java.util.concurrent.atomic.AtomicBoolean CALLBACK_OK =
                new java.util.concurrent.atomic.AtomicBoolean(true);

        @Bean
        @Primary
        UserDirectoryClient userDirectoryClient() {
            return ids -> ids.stream().distinct().collect(
                    java.util.stream.Collectors.toMap(String::valueOf,
                            id -> "User-" + id));
        }

        @Bean
        @Primary
        ApprovalDecisionNotifier approvalDecisionNotifier() {
            return (tenantId, instanceId, bizType, bizId, approved, comment, payload) -> {
                if (CALLBACK_OK.get()) {
                    return true;
                }
                throw new IllegalStateException("simulated callback failure");
            };
        }

        @Bean
        @Primary
        RoleMemberClient roleMemberClient() {
            return role -> switch (role) {
                case "R_COUNTER" -> List.of(6001L, 6002L);
                case "R_EMPTY" -> List.of();
                default -> List.of(APPLICANT);
            };
        }
    }

    private static final String TOKEN = "test-internal-token";
    private static final long TENANT = 7901L;
    private static final long OTHER_TENANT = 7902L;
    private static final long SCHEMA_TENANT = 7911L;
    private static final long APPLICANT = 4001L;
    private static final long ROLE_APPROVER = 4002L;
    private static final long USER_APPROVER = 5001L;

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
        registry.add("service.tenant.service-name", () -> "approval");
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
        registry.add("approval.callback.retry-ms", () -> "3600000");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private DecisionCallbackJob callbackJob;

    @Autowired
    private io.micrometer.core.instrument.MeterRegistry meterRegistry;

    @Test
    void twoStepApprovalAndRejectAndCancel() throws Exception {
        String definitionId = data(auth(post("/api/v1/approval/definitions"), APPLICANT,
                "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "LEAVE_APPROVAL",
                        "name", "请假审批",
                        "bizType", "LEAVE",
                        "steps", List.of(
                                Map.of("seq", 1, "name", "主管审批",
                                        "approverType", "ROLE", "approverRef", "R_SUPER"),
                                Map.of("seq", 2, "name", "人事审批",
                                        "approverType", "USER",
                                        "approverRef", String.valueOf(USER_APPROVER)))))))
                .asText();
        assertThat(definitionId).isNotBlank();

        String instanceId = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "LEAVE_APPROVAL",
                        "bizId", 1001, "bizNo", "QJ-1001", "title", "张三请假")))).asText();
        JsonNode roleTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), ROLE_APPROVER, "R_SUPER"));
        assertThat(roleTasks.path("total").asLong()).isEqualTo(1);
        String firstTask = roleTasks.path("records").get(0).path("id").asText();
        data(auth(post("/api/v1/approval/tasks/" + firstTask + "/approve"), ROLE_APPROVER,
                "R_SUPER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("comment", "同意"))));

        JsonNode userTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), USER_APPROVER, "R_USER"));
        assertThat(userTasks.path("total").asLong()).isEqualTo(1);
        assertThat(userTasks.path("records").get(0).path("stepSeq").asInt()).isEqualTo(2);
        String secondTask = userTasks.path("records").get(0).path("id").asText();
        data(auth(post("/api/v1/approval/tasks/" + secondTask + "/approve"), USER_APPROVER,
                "R_USER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("comment", "同意"))));

        JsonNode instance = data(auth(get("/api/v1/approval/instances/" + instanceId), APPLICANT,
                "R_USER"));
        assertThat(instance.path("status").asText()).isEqualTo("APPROVED");
        assertThat(instance.path("tasks").size()).isEqualTo(2);

        String rejectInstance = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "LEAVE_APPROVAL",
                        "bizId", 1002, "bizNo", "QJ-1002", "title", "李四请假")))).asText();
        JsonNode rejectTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), ROLE_APPROVER, "R_SUPER"));
        data(auth(post("/api/v1/approval/tasks/"
                + rejectTasks.path("records").get(0).path("id").asText() + "/reject"),
                ROLE_APPROVER, "R_SUPER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("comment", "材料不全"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + rejectInstance), APPLICANT,
                "R_USER")).path("status").asText()).isEqualTo("REJECTED");

        String cancelled = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "LEAVE_APPROVAL",
                        "bizId", 1003, "bizNo", "QJ-1003", "title", "王五请假")))).asText();
        data(auth(post("/api/v1/approval/instances/" + cancelled + "/cancel"), APPLICANT, "R_USER"));
        assertThat(data(auth(get("/api/v1/approval/instances/" + cancelled), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("CANCELLED");

        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        List<String> events = shared.queryForList(
                "SELECT event_type FROM approval_outbox WHERE tenant_id = ? AND status = 'PENDING'",
                String.class, TENANT);
        assertThat(events).contains("approval_definition.created",
                "approval_instance.submitted", "approval_instance.approved",
                "approval_instance.rejected", "approval_instance.cancelled");

        JsonNode other = data(auth(get("/api/v1/approval/instances"), OTHER_TENANT, 4902L,
                "SHARED", "R_USER"));
        assertThat(other.path("total").asLong()).isZero();
    }

    @Test
    void decisionCallbacksRetryUntilDelivered() throws Exception {
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "CALLBACK_FLOW",
                        "name", "回调重试流程",
                        "bizType", "EXPENSE",
                        "steps", List.of(Map.of("seq", 1, "name", "财务审批",
                                "approverType", "USER",
                                "approverRef", String.valueOf(USER_APPROVER)))))));
        String instanceId = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "CALLBACK_FLOW", "bizId", 8200,
                        "bizNo", "CB-8200", "title", "回调重试单据")))).asText();

        JdbcTemplate callbackJdbc = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        FakeRoleMembers.CALLBACK_OK.set(false);
        JsonNode tasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), USER_APPROVER, "R_USER"));
        data(auth(post("/api/v1/approval/tasks/"
                + tasks.path("records").get(0).path("id").asText() + "/approve"),
                USER_APPROVER, "R_USER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("comment", "同意"))));

        Long callbackId = callbackJdbc.queryForObject(
                "SELECT id FROM appr_decision_callback WHERE tenant_id = ? AND instance_id = ?",
                Long.class, TENANT, Long.valueOf(instanceId));
        assertThat(callbackJdbc.queryForObject(
                "SELECT status FROM appr_decision_callback WHERE id = ?", String.class,
                callbackId)).isEqualTo("PENDING");

        assertThat(callbackJob.deliverDue()).isZero();
        assertThat(callbackJdbc.queryForObject(
                "SELECT attempts FROM appr_decision_callback WHERE id = ?", Integer.class,
                callbackId)).isEqualTo(1);
        assertThat(callbackJdbc.queryForObject(
                "SELECT status FROM appr_decision_callback WHERE id = ?", String.class,
                callbackId)).isEqualTo("PENDING");

        FakeRoleMembers.CALLBACK_OK.set(true);
        callbackJdbc.update(
                "UPDATE appr_decision_callback SET next_attempt_at = NOW(3) WHERE id = ?",
                callbackId);
        assertThat(callbackJob.deliverDue()).isEqualTo(1);
        assertThat(callbackJdbc.queryForObject(
                "SELECT status FROM appr_decision_callback WHERE id = ?", String.class,
                callbackId)).isEqualTo("SENT");
        assertThat(callbackJdbc.queryForObject(
                "SELECT attempts FROM appr_decision_callback WHERE id = ?", Integer.class,
                callbackId)).isEqualTo(2);
    }

    @Test
    void legacyRoutesExposeFlowsAndInstances() throws Exception {
        String suffix = String.valueOf(System.nanoTime()).substring(8);
        String flowName = "旧版流程" + suffix;
        String flowId = data(auth(post("/api/v1/approval-flows"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "bizType", "LEAVE",
                        "name", flowName,
                        "minAmount", 0,
                        "enabled", 1,
                        "steps", List.of(Map.of(
                                "roleCode", "R_SUPER",
                                "approvalMode", "ANY",
                                "conditionOperator", "ALWAYS"))))))
                .asText();
        assertThat(flowId).isNotBlank();

        JsonNode flows = data(auth(get("/api/v1/approval-flows")
                .param("current", "1").param("size", "50").param("keyword", flowName),
                APPLICANT, "R_USER"));
        JsonNode flow = flows.path("records").get(0);
        assertThat(flow.path("id").asText()).isEqualTo(flowId);
        assertThat(flow.path("enabled").asInt()).isEqualTo(1);
        assertThat(flow.path("steps").get(0).path("roleCode").asText())
                .isEqualTo("R_SUPER");

        JsonNode definitions = data(auth(get("/api/v1/approval/definitions")
                .param("keyword", flowName), APPLICANT, "R_USER"));
        String code = definitions.path("records").get(0).path("code").asText();
        String bizNo = "OLD-" + suffix;
        String instanceId = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", code, "bizId", 8100,
                        "bizNo", bizNo, "title", "旧版单据" + suffix)))).asText();

        JsonNode page = data(auth(get("/api/v1/approvals")
                .param("keyword", bizNo), ROLE_APPROVER, "R_SUPER"));
        JsonNode instance = page.path("records").get(0);
        assertThat(instance.path("applicantName").asText())
                .isEqualTo("User-" + APPLICANT);
        assertThat(instance.path("canApprove").asBoolean()).isTrue();
        assertThat(instance.path("totalSteps").asInt()).isEqualTo(1);
        assertThat(instance.path("tasks").get(0).path("roleCode").asText())
                .isEqualTo("R_SUPER");

        data(auth(post("/api/v1/approvals/" + instanceId + "/approve"), ROLE_APPROVER,
                "R_SUPER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("comment", "旧版通过"))));
        assertThat(data(auth(get("/api/v1/approvals/" + instanceId), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("APPROVED");

        String rejectedBizNo = "OLD-REJ-" + suffix;
        String rejectedId = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", code, "bizId", 8101,
                        "bizNo", rejectedBizNo, "title", "旧版驳回" + suffix)))).asText();
        JsonNode batch = data(auth(post("/api/v1/approvals/batch-decide"), ROLE_APPROVER,
                "R_SUPER").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("ids", List.of(Long.valueOf(rejectedId)),
                        "approve", false, "comment", "旧版批量驳回"))));
        assertThat(batch.asInt()).isEqualTo(1);
        assertThat(data(auth(get("/api/v1/approvals/" + rejectedId), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("REJECTED");
    }

    @Test
    void amountAndExpressionConditionsSelectApplicableSteps() throws Exception {
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "AMOUNT_FLOW",
                        "name", "金额条件审批",
                        "bizType", "EXPENSE",
                        "steps", List.of(
                                Map.of("seq", 1, "name", "小额审批",
                                        "approverType", "USER",
                                        "approverRef", String.valueOf(USER_APPROVER),
                                        "conditionOperator", "LTE",
                                        "conditionAmount", 100),
                                Map.of("seq", 2, "name", "大额审批",
                                        "approverType", "USER",
                                        "approverRef", String.valueOf(ROLE_APPROVER),
                                        "conditionOperator", "GT",
                                        "conditionAmount", 100))))));

        String large = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "AMOUNT_FLOW",
                        "bizId", 2001, "bizNo", "BX-2001", "title", "大额报销",
                        "amount", 200)))).asText();
        JsonNode largeTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), ROLE_APPROVER, "R_USER"));
        assertThat(largeTasks.path("total").asLong()).isEqualTo(1);
        assertThat(largeTasks.path("records").get(0).path("stepSeq").asInt()).isEqualTo(2);
        data(auth(post("/api/v1/approval/tasks/"
                + largeTasks.path("records").get(0).path("id").asText() + "/approve"),
                ROLE_APPROVER, "R_USER")
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("comment", "同意"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + large), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("APPROVED");

        data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "AMOUNT_FLOW",
                        "bizId", 2002, "bizNo", "BX-2002", "title", "小额报销",
                        "amount", 50))));
        JsonNode smallTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), USER_APPROVER, "R_USER"));
        assertThat(smallTasks.path("total").asLong()).isEqualTo(1);
        assertThat(smallTasks.path("records").get(0).path("stepSeq").asInt()).isEqualTo(1);

        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "EXPRESSION_FLOW",
                        "name", "表达式审批",
                        "bizType", "PAYMENT",
                        "steps", List.of(Map.of(
                                "name", "银行付款审批",
                                "approverType", "USER",
                                "approverRef", String.valueOf(USER_APPROVER),
                                "conditionExpression", "payload.method = BANK"))))));

        String matched = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "EXPRESSION_FLOW",
                        "bizId", 2003, "bizNo", "PAY-2003", "title", "银行付款",
                        "amount", 10, "payload", "{\"method\":\"BANK\"}")))).asText();
        assertThat(data(auth(get("/api/v1/approval/instances/" + matched), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("PENDING");

        mvc.perform(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("definitionCode", "EXPRESSION_FLOW",
                                "bizId", 2004, "bizNo", "PAY-2004", "title", "现金付款",
                                "amount", 10, "payload", "{\"method\":\"CASH\"}"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("A0409"));
    }

    @Test
    void countersignRequiresEveryMemberAndRejectsEmptyRole() throws Exception {
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "COUNTER_FLOW",
                        "name", "会签审批",
                        "bizType", "PAYMENT",
                        "steps", List.of(Map.of(
                                "name", "会签",
                                "approverType", "ROLE",
                                "approverRef", "R_COUNTER",
                                "approvalMode", "ALL"))))));

        String instance = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "COUNTER_FLOW",
                        "bizId", 3001, "bizNo", "PAY-3001", "title", "会签付款",
                        "amount", 100)))).asText();

        JsonNode firstTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), 6001L, "R_USER"));
        assertThat(firstTasks.path("total").asLong()).isEqualTo(1);
        assertThat(firstTasks.path("records").get(0).path("approvalMode").asText())
                .isEqualTo("ALL");
        data(auth(post("/api/v1/approval/tasks/"
                + firstTasks.path("records").get(0).path("id").asText() + "/approve"),
                6001L, "R_USER")
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("comment", "同意"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + instance), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("PENDING");

        JsonNode secondTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), 6002L, "R_USER"));
        assertThat(secondTasks.path("total").asLong()).isEqualTo(1);
        data(auth(post("/api/v1/approval/tasks/"
                + secondTasks.path("records").get(0).path("id").asText() + "/approve"),
                6002L, "R_USER")
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("comment", "同意"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + instance), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("APPROVED");

        String rejected = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "COUNTER_FLOW",
                        "bizId", 3002, "bizNo", "PAY-3002", "title", "会签驳回",
                        "amount", 100)))).asText();
        JsonNode rejectTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), 6001L, "R_USER"));
        data(auth(post("/api/v1/approval/tasks/"
                + rejectTasks.path("records").get(0).path("id").asText() + "/reject"),
                6001L, "R_USER")
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("comment", "不同意"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + rejected), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("REJECTED");
        JsonNode remaining = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), 6002L, "R_USER"));
        assertThat(remaining.path("total").asLong()).isZero();

        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "EMPTY_FLOW",
                        "name", "无成员会签",
                        "bizType", "PAYMENT",
                        "steps", List.of(Map.of(
                                "name", "空会签",
                                "approverType", "ROLE",
                                "approverRef", "R_EMPTY",
                                "approvalMode", "ALL"))))));
        mvc.perform(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("definitionCode", "EMPTY_FLOW",
                                "bizId", 3003, "bizNo", "PAY-3003", "title", "空会签",
                                "amount", 100))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("A0409"));
    }

    @Test
    void ratioCountersignAdvancesAtConfiguredRatio() throws Exception {
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "RATIO_FLOW",
                        "name", "比例会签审批",
                        "bizType", "PAYMENT",
                        "steps", List.of(Map.of(
                                "name", "比例会签",
                                "approverType", "ROLE",
                                "approverRef", "R_COUNTER",
                                "approvalMode", "RATIO",
                                "approvalRatio", 50))))));

        String instance = data(auth(post("/api/v1/approval/instances"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("definitionCode", "RATIO_FLOW",
                        "bizId", 3101, "bizNo", "PAY-3101", "title", "比例会签付款",
                        "amount", 100)))).asText();

        JsonNode tasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING"), 6001L, "R_USER"));
        assertThat(tasks.path("total").asLong()).isEqualTo(1);
        assertThat(tasks.path("records").get(0).path("approvalMode").asText())
                .isEqualTo("RATIO");
        data(auth(post("/api/v1/approval/tasks/"
                + tasks.path("records").get(0).path("id").asText() + "/approve"),
                6001L, "R_USER")
                .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("comment", "同意"))));
        assertThat(data(auth(get("/api/v1/approval/instances/" + instance), APPLICANT, "R_USER"))
                .path("status").asText()).isEqualTo("APPROVED");
    }

    @Test
    void conditionTesterEvaluatesExpressions() throws Exception {
        JsonNode result = data(auth(post("/api/v1/approval/condition-test"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "expression", "(amount > 1000 OR payload.urgent = true)"
                                + " AND bizType = PAYMENT",
                        "bizType", "PAYMENT",
                        "bizNo", "PAY-TEST",
                        "amount", 1500,
                        "payload", Map.of("urgent", "true")))));
        assertThat(result.asBoolean()).isTrue();

        mvc.perform(auth(post("/api/v1/approval/condition-test"), APPLICANT, "R_USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of(
                                "expression", "amount > 1000 AND (bizType = PAYMENT",
                                "bizType", "PAYMENT",
                                "amount", 1500))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("A0400"));
    }

    @Test
    void bizTypeStartSelectsHighestMinAmountFlow() throws Exception {
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "EXPENSE_LOW",
                        "name", "小额费用",
                        "bizType", "EXPENSE_SELECT",
                        "minAmount", 0,
                        "steps", List.of(Map.of(
                                "name", "小额审批",
                                "approverType", "USER",
                                "approverRef", "6102"))))));
        data(auth(post("/api/v1/approval/definitions"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of(
                        "code", "EXPENSE_HIGH",
                        "name", "大额费用",
                        "bizType", "EXPENSE_SELECT",
                        "minAmount", 100,
                        "steps", List.of(Map.of(
                                "name", "大额审批",
                                "approverType", "USER",
                                "approverRef", "6101"))))));

        String large = data(auth(post("/api/v1/approval/instances/by-biz"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("bizType", "EXPENSE_SELECT", "bizId", 5001,
                        "bizNo", "BX-5001", "title", "大额费用单", "amount", 150)))).asText();
        assertThat(large).isNotBlank();
        JsonNode largeTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING")
                .param("keyword", "大额费用单"), 6101L, "R_USER"));
        assertThat(largeTasks.path("total").asLong()).isEqualTo(1);
        assertThat(largeTasks.path("records").get(0).path("stepName").asText())
                .isEqualTo("大额审批");

        mvc.perform(auth(post("/api/v1/approval/instances/by-biz"), APPLICANT, "R_USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("bizType", "EXPENSE_SELECT", "bizId", 5001,
                                "bizNo", "BX-5001", "title", "大额费用单", "amount", 150))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("A0409"));

        data(auth(post("/api/v1/approval/instances/by-biz"), APPLICANT, "R_USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("bizType", "EXPENSE_SELECT", "bizId", 5002,
                        "bizNo", "BX-5002", "title", "小额费用单", "amount", 50))));
        JsonNode smallTasks = data(auth(get("/api/v1/approval/tasks")
                .param("mine", "true").param("status", "PENDING")
                .param("keyword", "小额费用单"), 6102L, "R_USER"));
        assertThat(smallTasks.path("total").asLong()).isEqualTo(1);
        assertThat(smallTasks.path("records").get(0).path("stepName").asText())
                .isEqualTo("小额审批");

        mvc.perform(auth(post("/api/v1/approval/instances/by-biz"), APPLICANT, "R_USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("bizType", "NO_SUCH_BIZ", "bizId", 5003,
                                "bizNo", "NO-5003", "title", "无流程", "amount", 10))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("0000"));
    }

    @Test
    void failedCallbacksCanBeInspectedAndReplayed() throws Exception {
        long instanceId = 880001L;
        JdbcTemplate shared = new JdbcTemplate(new DriverManagerDataSource(
                jdbcUrl("control"), MYSQL.getUsername(), MYSQL.getPassword()));
        shared.update("""
                INSERT INTO appr_decision_callback
                    (id, tenant_id, instance_id, biz_type, biz_id, biz_no, approved,
                     comment, payload, status, attempts, next_attempt_at, last_error)
                VALUES (?, ?, ?, 'PURCHASE_ORDER', 1, 'CG-ADMIN', 1, 'ok', '{}',
                        'FAILED', 20, NOW(3), 'receiver down')
                """, 880011L, TENANT, instanceId);

        JsonNode page = data(auth(get("/api/v1/approval/decision-callbacks")
                .param("status", "FAILED"), TENANT, APPLICANT, "SHARED", "R_SUPER"));
        assertThat(page.path("total").asLong()).isEqualTo(1);
        assertThat(page.path("records").get(0).path("lastError").asText())
                .isEqualTo("receiver down");

        JsonNode summary = data(auth(get("/api/v1/approval/decision-callbacks/summary"),
                TENANT, APPLICANT, "SHARED", "R_SUPER"));
        assertThat(summary.path("failed").asLong()).isEqualTo(1);
        assertThat(summary.path("healthy").asBoolean()).isFalse();

        callbackJob.deliverDue();
        assertThat(meterRegistry.get("approval_callback_failed").gauge().value())
                .isEqualTo(summary.path("failed").asDouble());

        data(auth(post("/api/v1/approval/decision-callbacks/880011/retry"),
                TENANT, APPLICANT, "SHARED", "R_SUPER"));
        Map<String, Object> row = shared.queryForMap("""
                SELECT status, attempts, last_error FROM appr_decision_callback WHERE id = ?
                """, 880011L);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(((Number) row.get("attempts")).intValue()).isZero();
        assertThat(row.get("last_error")).isNull();

        mvc.perform(auth(get("/api/v1/approval/decision-callbacks"),
                        TENANT, APPLICANT, "SHARED", "R_USER"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("A0403"));
    }

    @Test
    void schemaTenantMigrationAndDefinition() throws Exception {
        JsonNode applied = data(post("/internal/service-migration/upgrade")
                .header("X-Internal-Token", TOKEN)
                .header("X-Tenant-Id", SCHEMA_TENANT)
                .header("X-Tenant-Isolation", "SCHEMA")
                .param("apply", "true"));
        assertThat(applied.path("success").asBoolean()).isTrue();
        assertThat(applied.path("schema").asText())
                .isEqualTo("tenant_" + SCHEMA_TENANT + "_approval");

        data(auth(post("/api/v1/approval/definitions"), SCHEMA_TENANT, 4900L,
                "SCHEMA", "R_SUPER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("code", "EXPENSE", "name", "费用审批",
                        "bizType", "EXPENSE",
                        "steps", List.of(Map.of("name", "审批",
                                "approverType", "ROLE", "approverRef", "R_SUPER"))))));
        JsonNode definitions = data(auth(get("/api/v1/approval/definitions"),
                SCHEMA_TENANT, 4900L, "SCHEMA", "R_SUPER"));
        assertThat(definitions.path("total").asLong()).isEqualTo(1);
    }

    @Test
    void missingTenantHeaderIsRejected() throws Exception {
        mvc.perform(get("/api/v1/approval/tasks")).andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder,
                                               long userId, String roles) {
        return auth(builder, TENANT, userId, "SHARED", roles);
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder,
                                               long tenantId, long userId, String isolation,
                                               String roles) {
        return builder.header("X-Tenant-Id", tenantId)
                .header("X-Tenant-Isolation", isolation)
                .header("X-User-Id", userId)
                .header("X-User-Roles", roles);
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
}
