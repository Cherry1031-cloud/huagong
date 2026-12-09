package com.huagong.erp.approval;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ApprovalService {

    private static final Set<String> CONDITION_OPERATORS = Set.of(
            "ALWAYS", "GT", "GTE", "LT", "LTE", "EQ", "NE");
    private static final Set<String> APPROVAL_MODES = Set.of("ANY", "ALL", "RATIO", "COUNT");
    private static final Pattern EXPRESSION = Pattern.compile(
            "\\s*([A-Za-z][A-Za-z0-9_.-]{0,80})\\s*(>=|<=|!=|==|=|>|<|contains)\\s*(.+?)\\s*",
            Pattern.CASE_INSENSITIVE);

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;
    private final RoleMemberClient roleMembers;
    private final UserDirectoryClient userDirectory;

    public ApprovalService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                           ObjectMapper json, RoleMemberClient roleMembers,
                           UserDirectoryClient userDirectory) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
        this.roleMembers = roleMembers;
        this.userDirectory = userDirectory;
    }

    public PageResult<ApprovalDtos.DefinitionView> definitions(ApprovalQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        String where = " WHERE tenant_id = :tenantId AND deleted_at IS NULL"
                + (StringUtils.hasText(query.getKeyword())
                ? " AND (name LIKE :keyword OR code LIKE :keyword)" : "");
        if (StringUtils.hasText(query.getKeyword())) {
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM appr_definition" + where,
                params, Long.class);
        List<ApprovalDtos.DefinitionView> records = named.query(
                "SELECT * FROM appr_definition" + where
                        + " ORDER BY id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> definitionView(rs.getLong("id"),
                        rs.getString("code"), rs.getString("name"), rs.getString("biz_type"),
                        rs.getBigDecimal("min_amount"), rs.getInt("status"),
                        rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public ApprovalDtos.DefinitionView definition(long id) {
        List<ApprovalDtos.DefinitionView> rows = jdbc.query("""
                SELECT * FROM appr_definition
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> definitionView(rs.getLong("id"), rs.getString("code"),
                rs.getString("name"), rs.getString("biz_type"),
                rs.getBigDecimal("min_amount"), rs.getInt("status"),
                rs.getString("remark")), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("审批流不存在");
        }
        return rows.get(0);
    }

    @Transactional
    public long createDefinition(ApprovalDtos.DefinitionRequest request) {
        validateSteps(request.steps());
        long id = ids.next();
        jdbc.update("""
                INSERT INTO appr_definition
                    (id, tenant_id, code, name, biz_type, min_amount, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.code(), request.name(),
                request.bizType(), request.minAmount() == null
                        ? java.math.BigDecimal.ZERO : request.minAmount(),
                request.status() == null ? 1 : request.status(), request.remark());
        writeSteps(id, request.steps());
        event("APPROVAL_DEFINITION", id, "approval_definition.created",
                Map.of("id", String.valueOf(id), "code", request.code()));
        return id;
    }

    @Transactional
    public void updateDefinition(long id, ApprovalDtos.DefinitionRequest request) {
        validateSteps(request.steps());
        int updated = jdbc.update("""
                UPDATE appr_definition SET code = ?, name = ?, biz_type = ?, min_amount = ?,
                    status = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.code(), request.name(), request.bizType(),
                request.minAmount() == null ? java.math.BigDecimal.ZERO : request.minAmount(),
                request.status() == null ? 1 : request.status(), request.remark(), id,
                TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("审批流不存在");
        }
        jdbc.update("DELETE FROM appr_definition_step WHERE tenant_id = ? AND definition_id = ?",
                TenantContext.tenantId(), id);
        writeSteps(id, request.steps());
    }

    @Transactional
    public void deleteDefinition(long id) {
        jdbc.update("""
                UPDATE appr_definition SET deleted_at = NOW(3), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
    }

    private void validateSteps(List<ApprovalDtos.StepRequest> steps) {
        if (steps == null || steps.isEmpty()) {
            throw BizException.badRequest("审批步骤不能为空");
        }
        for (ApprovalDtos.StepRequest step : steps) {
            String mode = normalizeMode(step.approvalMode());
            if (!APPROVAL_MODES.contains(mode)) {
                throw BizException.badRequest("不支持的审批方式：" + step.approvalMode());
            }
            if ("RATIO".equals(mode) && (step.approvalRatio() == null
                    || step.approvalRatio().signum() <= 0
                    || step.approvalRatio().compareTo(java.math.BigDecimal.valueOf(100)) > 0)) {
                throw BizException.badRequest("会签比例必须在 0 到 100 之间");
            }
            if ("COUNT".equals(mode) && (step.approvalCount() == null
                    || step.approvalCount() < 1)) {
                throw BizException.badRequest("会签人数必须大于 0");
            }
            String operator = normalizeOperator(step.conditionOperator());
            if (!CONDITION_OPERATORS.contains(operator)) {
                throw BizException.badRequest("不支持的条件运算符：" + step.conditionOperator());
            }
            if (!"ALWAYS".equals(operator) && step.conditionAmount() == null
                    && !StringUtils.hasText(step.conditionExpression())) {
                throw BizException.badRequest("条件金额不能为空：" + step.name());
            }
            if (StringUtils.hasText(step.conditionExpression())) {
                validateExpression(step.conditionExpression());
            }
        }
    }

    private void validateExpression(String expression) {
        ApprovalConditionEvaluator.validate(expression);
    }

    private void writeSteps(long definitionId, List<ApprovalDtos.StepRequest> steps) {
        int index = 1;
        for (var step : steps) {
            jdbc.update("""
                    INSERT INTO appr_definition_step
                        (id, tenant_id, definition_id, seq, name, approver_type, approver_ref,
                         remark, approval_mode, approval_ratio, approval_count,
                         condition_operator, condition_amount, condition_expression)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), definitionId,
                    step.seq() == null ? index : step.seq(), step.name(),
                    step.approverType().toUpperCase(), step.approverRef(), step.remark(),
                    normalizeMode(step.approvalMode()),
                    "RATIO".equals(normalizeMode(step.approvalMode()))
                            ? step.approvalRatio() : null,
                    "COUNT".equals(normalizeMode(step.approvalMode()))
                            ? step.approvalCount() : null,
                    normalizeOperator(step.conditionOperator()),
                    step.conditionAmount(),
                    StringUtils.hasText(step.conditionExpression())
                            ? step.conditionExpression().trim() : null);
            index++;
        }
    }

    private String normalizeOperator(String operator) {
        return operator == null || operator.isBlank() ? "ALWAYS" : operator.trim().toUpperCase();
    }

    private String normalizeMode(String mode) {
        return mode == null || mode.isBlank() ? "ANY" : mode.trim().toUpperCase();
    }

    private ApprovalDtos.DefinitionView definitionView(long id, String code, String name,
                                                       String bizType, java.math.BigDecimal minAmount,
                                                       int status, String remark) {
        List<ApprovalDtos.StepView> steps = jdbc.query("""
                SELECT * FROM appr_definition_step
                WHERE tenant_id = ? AND definition_id = ? AND deleted_at IS NULL ORDER BY seq
                """, (rs, rowNum) -> new ApprovalDtos.StepView(
                String.valueOf(rs.getLong("id")), rs.getInt("seq"), rs.getString("name"),
                rs.getString("approver_type"), rs.getString("approver_ref"),
                rs.getString("remark"), rs.getString("approval_mode"),
                rs.getBigDecimal("approval_ratio"), rs.getObject("approval_count", Integer.class),
                rs.getString("condition_operator"), rs.getBigDecimal("condition_amount"),
                rs.getString("condition_expression")), TenantContext.tenantId(), id);
        return new ApprovalDtos.DefinitionView(String.valueOf(id), code, name, bizType,
                minAmount, status, remark, steps);
    }

    // ---------------------------------------------------------------- instances

    @Transactional
    public long submit(ApprovalDtos.InstanceRequest request) {
        List<DefinitionRecord> definitions = jdbc.query("""
                SELECT * FROM appr_definition
                WHERE code = ? AND tenant_id = ? AND status = 1 AND deleted_at IS NULL
                """, (rs, rowNum) -> new DefinitionRecord(rs.getLong("id"),
                rs.getString("code"), rs.getString("biz_type")), request.definitionCode(),
                TenantContext.tenantId());
        if (definitions.isEmpty()) {
            throw BizException.notFound("审批流不存在或已停用");
        }
        return doSubmit(definitions.get(0), request);
    }

    /**
     * Monolith-compatible start semantics: pick the enabled flow for a business
     * type whose min_amount is the highest one not above the document amount.
     * Returns null when no flow matches so the caller can proceed without approval.
     */
    @Transactional
    public Long submitByBiz(ApprovalDtos.BizInstanceRequest request) {
        BigDecimal amount = request.amount() == null ? BigDecimal.ZERO : request.amount();
        List<DefinitionRecord> definitions = jdbc.query("""
                SELECT * FROM appr_definition
                WHERE tenant_id = ? AND biz_type = ? AND status = 1
                  AND min_amount <= ? AND deleted_at IS NULL
                ORDER BY min_amount DESC, id DESC
                LIMIT 1
                """, (rs, rowNum) -> new DefinitionRecord(rs.getLong("id"),
                rs.getString("code"), rs.getString("biz_type")),
                TenantContext.tenantId(), request.bizType(), amount);
        if (definitions.isEmpty()) {
            return null;
        }
        Long pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM appr_instance
                WHERE tenant_id = ? AND biz_type = ? AND biz_id = ?
                  AND status = 'PENDING' AND deleted_at IS NULL
                """, Long.class, TenantContext.tenantId(), request.bizType(),
                request.bizId());
        if (pending != null && pending > 0) {
            throw BizException.conflict("该业务已有待审批记录");
        }
        return doSubmit(definitions.get(0), new ApprovalDtos.InstanceRequest(
                definitions.get(0).code(), request.bizId(), request.bizNo(), request.title(),
                request.amount(), request.payload(), request.remark()));
    }

    private long doSubmit(DefinitionRecord definition, ApprovalDtos.InstanceRequest request) {
        List<StepRecord> steps = steps(definition.id());
        if (steps.isEmpty()) {
            throw BizException.conflict("审批流没有配置步骤");
        }
        BigDecimal amount = request.amount() == null ? BigDecimal.ZERO : request.amount();
        Map<String, String> payload = payloadFields(request.payload());
        List<StepRecord> applicable = steps.stream()
                .filter(step -> matches(step, definition.bizType(), request.bizNo(),
                        amount, payload))
                .toList();
        if (applicable.isEmpty()) {
            throw BizException.conflict("没有满足条件的审批步骤");
        }
        for (StepRecord step : applicable) {
            if ("ALL".equalsIgnoreCase(step.approvalMode())
                    && roleMembers.members(step.approverRef()).isEmpty()) {
                throw BizException.conflict("会签步骤没有可审批用户：" + step.approverRef());
            }
        }
        StepRecord first = applicable.get(0);
        long id = ids.next();
        jdbc.update("""
                INSERT INTO appr_instance
                    (id, tenant_id, definition_id, biz_type, biz_id, biz_no, title, amount,
                     payload, applicant_id, status, current_step, submitted_at, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, NOW(3), ?)
                """, id, TenantContext.tenantId(), definition.id(), definition.bizType(),
                request.bizId(), request.bizNo(), request.title(), amount,
                StringUtils.hasText(request.payload()) ? request.payload() : null,
                TenantContext.userId(), first.seq(), request.remark());
        enterStep(id, first);
        event("APPROVAL_INSTANCE", id, "approval_instance.submitted", Map.of(
                "id", String.valueOf(id), "bizType", definition.bizType(),
                "bizId", request.bizId() == null ? "" : String.valueOf(request.bizId()),
                "title", request.title()));
        return id;
    }

    private void enterStep(long instanceId, StepRecord step) {
        String mode = step.approvalMode() == null ? "ANY" : step.approvalMode().toUpperCase();
        if ("ALL".equals(mode) || "RATIO".equals(mode) || "COUNT".equals(mode)) {
            List<Long> members = roleMembers.members(step.approverRef());
            if (members.isEmpty()) {
                log.warn("{} step {} of instance {} has no eligible users; falling back to a role task",
                        mode, step.seq(), instanceId);
                createTask(instanceId, step, "ANY", null, 1);
                return;
            }
            int required = requiredApprovals(step, members.size());
            for (Long member : members) {
                createTask(instanceId, step, mode, member, required);
            }
            return;
        }
        createTask(instanceId, step, "ANY", null, 1);
    }

    private int requiredApprovals(StepRecord step, int total) {
        String mode = step.approvalMode() == null ? "ANY" : step.approvalMode().toUpperCase();
        return switch (mode) {
            case "ALL" -> total;
            case "RATIO" -> {
                BigDecimal ratio = step.approvalRatio() == null
                        ? BigDecimal.valueOf(100) : step.approvalRatio();
                int value = BigDecimal.valueOf(total).multiply(ratio)
                        .divide(BigDecimal.valueOf(100), 0, java.math.RoundingMode.CEILING)
                        .intValue();
                yield Math.max(1, Math.min(total, value));
            }
            case "COUNT" -> {
                int value = step.approvalCount() == null ? total : step.approvalCount();
                yield Math.max(1, Math.min(total, value));
            }
            default -> 1;
        };
    }

    private void createTask(long instanceId, StepRecord step, String approvalMode,
                            Long approverId, int requiredApprovals) {
        jdbc.update("""
                INSERT INTO appr_task
                    (id, tenant_id, instance_id, step_seq, step_name, approver_type,
                     approver_ref, approval_mode, required_approvals, approver_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
                """, ids.next(), TenantContext.tenantId(), instanceId, step.seq(), step.name(),
                step.approverType(), step.approverRef(), approvalMode, requiredApprovals,
                approverId);
    }

    public PageResult<ApprovalDtos.InstanceView> instances(ApprovalQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (title LIKE :keyword OR biz_no LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getBizType())) {
            where.append(" AND biz_type = :bizType");
            params.addValue("bizType", query.getBizType().trim());
        }
        if (query.isMine()) {
            where.append(" AND applicant_id = :applicantId");
            params.addValue("applicantId", TenantContext.userId());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM appr_instance" + where,
                params, Long.class);
        List<ApprovalDtos.InstanceView> records = named.query(
                "SELECT * FROM appr_instance" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> instanceView(rs.getLong("id")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public ApprovalDtos.InstanceView instance(long id) {
        return instanceView(id);
    }

    private ApprovalDtos.InstanceView instanceView(long id) {
        List<ApprovalDtos.InstanceView> rows = jdbc.query("""
                SELECT * FROM appr_instance
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new ApprovalDtos.InstanceView(
                String.valueOf(rs.getLong("id")),
                String.valueOf(rs.getLong("definition_id")), rs.getString("biz_type"),
                rs.getObject("biz_id") == null ? null : String.valueOf(rs.getLong("biz_id")),
                rs.getString("biz_no"), rs.getString("title"), rs.getBigDecimal("amount"),
                String.valueOf(rs.getLong("applicant_id")), rs.getString("status"),
                rs.getInt("current_step"),
                rs.getObject("submitted_at", LocalDateTime.class),
                rs.getObject("finished_at", LocalDateTime.class),
                rs.getObject("created_at", LocalDateTime.class), List.of()),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("审批实例不存在");
        }
        ApprovalDtos.InstanceView base = rows.get(0);
        return new ApprovalDtos.InstanceView(base.id(), base.definitionId(), base.bizType(),
                base.bizId(), base.bizNo(), base.title(), base.amount(), base.applicantId(),
                base.status(), base.currentStep(), base.submittedAt(), base.finishedAt(),
                base.createdAt(), taskViews(id));
    }

    private List<ApprovalDtos.TaskView> taskViews(long instanceId) {
        return jdbc.query("""
                SELECT t.*, i.title, i.biz_type, i.biz_no, i.applicant_id
                FROM appr_task t
                JOIN appr_instance i ON i.id = t.instance_id AND i.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.instance_id = ? AND t.deleted_at IS NULL
                ORDER BY t.step_seq, t.id
                """, (rs, rowNum) -> taskView(rs), TenantContext.tenantId(), instanceId);
    }

    @Transactional
    public void cancel(long id) {
        List<ApprovalDtos.InstanceView> rows = jdbc.query("""
                SELECT * FROM appr_instance
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new ApprovalDtos.InstanceView(
                String.valueOf(rs.getLong("id")),
                String.valueOf(rs.getLong("definition_id")), rs.getString("biz_type"), null,
                null, null, null, String.valueOf(rs.getLong("applicant_id")),
                rs.getString("status"), rs.getInt("current_step"), null, null, null, List.of()),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("审批实例不存在");
        }
        ApprovalDtos.InstanceView instance = rows.get(0);
        if (!"PENDING".equals(instance.status())) {
            throw BizException.conflict("只有审批中的实例可以撤销");
        }
        if (!String.valueOf(TenantContext.userId()).equals(instance.applicantId())
                && !TenantContext.require().roles().contains("R_SUPER")) {
            throw BizException.forbidden("只有申请人或管理员可以撤销");
        }
        jdbc.update("""
                UPDATE appr_instance SET status = 'CANCELLED', finished_at = NOW(3),
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, id, TenantContext.tenantId());
        jdbc.update("""
                UPDATE appr_task SET status = 'CANCELLED', action_at = NOW(3), updated_at = NOW(3)
                WHERE instance_id = ? AND tenant_id = ? AND status = 'PENDING'
                """, id, TenantContext.tenantId());
        event("APPROVAL_INSTANCE", id, "approval_instance.cancelled",
                Map.of("id", String.valueOf(id)));
    }

    // -------------------------------------------------------------------- tasks

    public PageResult<ApprovalDtos.TaskView> tasks(ApprovalQuery query) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
        StringBuilder where = new StringBuilder(" WHERE t.tenant_id = :tenantId"
                + " AND t.deleted_at IS NULL");
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND t.status = :status");
            params.addValue("status", query.getStatus());
        }
        if (query.isMine()) {
            List<String> roles = TenantContext.require().roles();
            where.append(" AND ((t.approver_id = :userId) OR (t.approver_id IS NULL AND ("
                    + "(t.approver_type = 'USER' AND t.approver_ref = :userId)");
            params.addValue("userId", String.valueOf(TenantContext.userId()));
            if (!roles.isEmpty()) {
                where.append(" OR (t.approver_type = 'ROLE' AND t.approver_ref IN (:roles))");
                params.addValue("roles", roles);
            }
            where.append(")))");
        }
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (i.title LIKE :keyword OR i.biz_no LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM appr_task t"
                + " JOIN appr_instance i ON i.id = t.instance_id AND i.tenant_id = t.tenant_id"
                + where, params, Long.class);
        List<ApprovalDtos.TaskView> records = named.query("""
                SELECT t.*, i.title, i.biz_type, i.biz_no, i.applicant_id
                FROM appr_task t
                JOIN appr_instance i ON i.id = t.instance_id AND i.tenant_id = t.tenant_id
                """ + where + " ORDER BY t.created_at, t.id LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> taskView(rs));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    @Transactional
    public void approve(long taskId, String comment) {
        TaskRecord task = requireTask(taskId);
        authorize(task);
        if (!"PENDING".equals(task.status())) {
            throw BizException.conflict("任务已处理");
        }
        // Locking read serializes concurrent countersign decisions on this step.
        List<PendingTask> pending = pendingTasksForUpdate(task.instanceId(), task.stepSeq());
        if (pending.stream().noneMatch(item -> item.id() == taskId)) {
            throw BizException.conflict("任务已处理");
        }
        jdbc.update("""
                UPDATE appr_task SET status = 'APPROVED', action_at = NOW(3), comment = ?,
                    approver_id = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'PENDING'
                """, comment, TenantContext.userId(), taskId, TenantContext.tenantId());
        Long approvedCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM appr_task
                WHERE tenant_id = ? AND instance_id = ? AND step_seq = ?
                  AND status = 'APPROVED' AND deleted_at IS NULL
                """, Long.class, TenantContext.tenantId(), task.instanceId(), task.stepSeq());
        int required = task.requiredApprovals() == null ? 1 : task.requiredApprovals();
        if ((approvedCount == null ? 0 : approvedCount) < required) {
            return;
        }
        if (pending.size() > 1) {
            jdbc.update("""
                    UPDATE appr_task SET status = 'CANCELLED', action_at = NOW(3),
                        updated_at = NOW(3)
                    WHERE tenant_id = ? AND instance_id = ? AND step_seq = ?
                      AND status = 'PENDING'
                    """, TenantContext.tenantId(), task.instanceId(), task.stepSeq());
        }
        List<StepRecord> applicable = steps(task.definitionId()).stream()
                .filter(step -> matches(step, task.bizType(), task.bizNo(), task.amount(),
                        payloadFields(task.payload())))
                .toList();
        int position = -1;
        for (int index = 0; index < applicable.size(); index++) {
            if (applicable.get(index).seq() == task.stepSeq()) {
                position = index;
                break;
            }
        }
        if (position < 0) {
            throw BizException.conflict("当前步骤已不满足审批条件");
        }
        if (position + 1 < applicable.size()) {
            StepRecord step = applicable.get(position + 1);
            enterStep(task.instanceId(), step);
            jdbc.update("""
                    UPDATE appr_instance SET current_step = ?, updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, step.seq(), task.instanceId(), TenantContext.tenantId());
            event("APPROVAL_INSTANCE", task.instanceId(), "approval_task.approved",
                    Map.of("id", String.valueOf(task.instanceId()),
                            "step", step.seq()));
        } else {
            jdbc.update("""
                    UPDATE appr_instance SET status = 'APPROVED', finished_at = NOW(3),
                        updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, task.instanceId(), TenantContext.tenantId());
            event("APPROVAL_INSTANCE", task.instanceId(), "approval_instance.approved",
                    Map.of("id", String.valueOf(task.instanceId()),
                            "bizType", task.bizType(),
                            "bizId", task.bizId() == null ? "" : String.valueOf(task.bizId())));
            enqueueDecision(task, true, comment);
        }
    }

    @Transactional
    public void reject(long taskId, String comment) {
        TaskRecord task = requireTask(taskId);
        authorize(task);
        if (!"PENDING".equals(task.status())) {
            throw BizException.conflict("任务已处理");
        }
        jdbc.update("""
                UPDATE appr_task SET status = 'REJECTED', action_at = NOW(3), comment = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'PENDING'
                """, comment, taskId, TenantContext.tenantId());
        jdbc.update("""
                UPDATE appr_instance SET status = 'REJECTED', finished_at = NOW(3),
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, task.instanceId(), TenantContext.tenantId());
        jdbc.update("""
                UPDATE appr_task SET status = 'CANCELLED', action_at = NOW(3), updated_at = NOW(3)
                WHERE instance_id = ? AND tenant_id = ? AND status = 'PENDING'
                """, task.instanceId(), TenantContext.tenantId());
        event("APPROVAL_INSTANCE", task.instanceId(), "approval_instance.rejected",
                Map.of("id", String.valueOf(task.instanceId()),
                        "bizType", task.bizType(),
                        "bizId", task.bizId() == null ? "" : String.valueOf(task.bizId()),
                        "comment", comment == null ? "" : comment));
        enqueueDecision(task, false, comment);
    }

    /**
     * Durable callback outbox: the decision is committed even when the
     * monolith is down; the retry job delivers it later.
     */
    private void enqueueDecision(TaskRecord task, boolean approved, String comment) {
        jdbc.update("""
                INSERT INTO appr_decision_callback
                    (id, tenant_id, instance_id, biz_type, biz_id, biz_no, approved,
                     comment, payload, status, attempts, next_attempt_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, NOW(3))
                ON DUPLICATE KEY UPDATE id = id
                """, ids.next(), TenantContext.tenantId(), task.instanceId(),
                task.bizType(), task.bizId(), task.bizNo(), approved ? 1 : 0,
                comment, task.payload());
    }

    private void authorize(TaskRecord task) {
        String userId = String.valueOf(TenantContext.userId());
        boolean superUser = TenantContext.require().roles().contains("R_SUPER");
        if (superUser) {
            return;
        }
        if (task.approverId() != null) {
            if (userId.equals(String.valueOf(task.approverId()))) {
                return;
            }
            throw BizException.forbidden("不是该审批任务的审批人");
        }
        if ("USER".equals(task.approverType())) {
            if (!userId.equals(task.approverRef())) {
                throw BizException.forbidden("不是该审批任务的审批人");
            }
            return;
        }
        if ("ROLE".equals(task.approverType())) {
            if (!TenantContext.require().roles().contains(task.approverRef())) {
                throw BizException.forbidden("不是该审批任务的审批角色");
            }
            return;
        }
        throw BizException.forbidden("不支持的审批人类型");
    }

    private List<PendingTask> pendingTasksForUpdate(long instanceId, int stepSeq) {
        return jdbc.query("""
                SELECT id, approver_type, approver_ref, approver_id
                FROM appr_task
                WHERE tenant_id = ? AND instance_id = ? AND step_seq = ?
                  AND status = 'PENDING' AND deleted_at IS NULL
                ORDER BY id FOR UPDATE
                """, (rs, rowNum) -> new PendingTask(rs.getLong("id"),
                rs.getString("approver_type"), rs.getString("approver_ref"),
                rs.getObject("approver_id", Long.class)),
                TenantContext.tenantId(), instanceId, stepSeq);
    }

    private TaskRecord requireTask(long id) {
        List<TaskRecord> rows = jdbc.query("""
                SELECT t.*, i.definition_id, i.biz_type, i.biz_id, i.biz_no,
                       i.amount, i.payload
                FROM appr_task t
                JOIN appr_instance i ON i.id = t.instance_id AND i.tenant_id = t.tenant_id
                WHERE t.id = ? AND t.tenant_id = ? AND t.deleted_at IS NULL
                """, (rs, rowNum) -> new TaskRecord(rs.getLong("id"),
                rs.getLong("instance_id"), rs.getLong("definition_id"),
                rs.getInt("step_seq"), rs.getString("approver_type"),
                rs.getString("approver_ref"), rs.getString("status"),
                rs.getString("approval_mode"), rs.getObject("required_approvals", Integer.class),
                rs.getObject("approver_id", Long.class),
                rs.getString("biz_type"), rs.getObject("biz_id", Long.class),
                rs.getString("biz_no"), rs.getBigDecimal("amount"),
                rs.getString("payload")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("审批任务不存在");
        }
        return rows.get(0);
    }

    private List<StepRecord> steps(long definitionId) {
        return jdbc.query("""
                SELECT * FROM appr_definition_step
                WHERE tenant_id = ? AND definition_id = ? AND deleted_at IS NULL ORDER BY seq
                """, (rs, rowNum) -> new StepRecord(rs.getInt("seq"), rs.getString("name"),
                rs.getString("approver_type"), rs.getString("approver_ref"),
                rs.getString("approval_mode"), rs.getBigDecimal("approval_ratio"),
                rs.getObject("approval_count", Integer.class),
                rs.getString("condition_operator"),
                rs.getBigDecimal("condition_amount"), rs.getString("condition_expression")),
                TenantContext.tenantId(), definitionId);
    }

    private StepRecord firstApplicable(List<StepRecord> steps, String bizType, String bizNo,
                                       BigDecimal amount, Map<String, String> payload) {
        return steps.stream()
                .filter(step -> matches(step, bizType, bizNo, amount, payload))
                .findFirst()
                .orElseThrow(() -> BizException.conflict("没有满足条件的审批步骤"));
    }

    private boolean matches(StepRecord step, String bizType, String bizNo, BigDecimal amount,
                            Map<String, String> payload) {
        if (StringUtils.hasText(step.conditionExpression())) {
            return evaluate(step.conditionExpression(), bizType, bizNo, amount, payload);
        }
        String operator = step.conditionOperator();
        if (operator == null || operator.isBlank() || "ALWAYS".equalsIgnoreCase(operator)) {
            return true;
        }
        if (step.conditionAmount() == null) {
            return false;
        }
        int cmp = (amount == null ? BigDecimal.ZERO : amount)
                .compareTo(step.conditionAmount());
        return switch (operator.toUpperCase()) {
            case "GT" -> cmp > 0;
            case "GTE" -> cmp >= 0;
            case "LT" -> cmp < 0;
            case "LTE" -> cmp <= 0;
            case "EQ" -> cmp == 0;
            case "NE" -> cmp != 0;
            default -> false;
        };
    }

    private boolean evaluate(String expression, String bizType, String bizNo, BigDecimal amount,
                             Map<String, String> payload) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("amount", (amount == null ? BigDecimal.ZERO : amount)
                .stripTrailingZeros().toPlainString());
        values.put("biztype", bizType);
        values.put("bizno", bizNo);
        values.putAll(payload);
        return ApprovalConditionEvaluator.evaluate(expression, values);
    }

    private String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '\'' || first == '"') && first == last) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    private BigDecimal numeric(String value) {
        try {
            return new BigDecimal(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private Map<String, String> payloadFields(String payload) {
        if (!StringUtils.hasText(payload)) {
            return Map.of();
        }
        try {
            JsonNode node = json.readTree(payload);
            if (node == null || !node.isObject()) {
                return Map.of();
            }
            Map<String, String> result = new java.util.LinkedHashMap<>();
            flatten("payload", node, result);
            return result;
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private void flatten(String prefix, JsonNode node, Map<String, String> result) {
        if (node == null) {
            return;
        }
        if (node.isValueNode()) {
            result.put(prefix.toLowerCase(), node.asText());
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(entry -> flatten(
                    prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey(),
                    entry.getValue(), result));
        }
    }

    private static ApprovalDtos.TaskView taskView(java.sql.ResultSet rs) {
        try {
            return new ApprovalDtos.TaskView(
                    String.valueOf(rs.getLong("id")),
                    String.valueOf(rs.getLong("instance_id")),
                    rs.getString("title"), rs.getString("biz_type"), rs.getString("biz_no"),
                    String.valueOf(rs.getLong("applicant_id")),
                    rs.getInt("step_seq"), rs.getString("step_name"),
                    rs.getString("approver_type"), rs.getString("approver_ref"),
                    rs.getString("approval_mode"),
                    rs.getObject("approver_id") == null ? null
                            : String.valueOf(rs.getLong("approver_id")),
                    rs.getString("status"),
                    rs.getObject("action_at", LocalDateTime.class), rs.getString("comment"),
                    rs.getObject("created_at", LocalDateTime.class));
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    // ------------------------------------------------ legacy monolith-compatible API

    public PageResult<ApprovalDtos.LegacyFlowView> legacyFlows(ApprovalQuery query) {
        PageResult<ApprovalDtos.DefinitionView> page = definitions(query);
        List<ApprovalDtos.LegacyFlowView> records = page.records().stream()
                .map(this::legacyFlowView).toList();
        return new PageResult<>(records, page.total(), page.current(), page.size());
    }

    public ApprovalDtos.LegacyFlowView legacyFlow(long id) {
        return legacyFlowView(definition(id));
    }

    @Transactional
    public long createLegacyFlow(ApprovalDtos.LegacyFlowRequest request) {
        return createDefinition(toDefinition(request, "FLOW_" + ids.next()));
    }

    @Transactional
    public void updateLegacyFlow(long id, ApprovalDtos.LegacyFlowRequest request) {
        ApprovalDtos.DefinitionView current = definition(id);
        updateDefinition(id, toDefinition(request, current.code()));
    }

    @Transactional
    public void deleteLegacyFlow(long id) {
        deleteDefinition(id);
    }

    private ApprovalDtos.DefinitionRequest toDefinition(ApprovalDtos.LegacyFlowRequest request,
                                                        String code) {
        List<ApprovalDtos.StepRequest> steps = request.steps().stream()
                .map(step -> new ApprovalDtos.StepRequest(null, step.roleCode(), "ROLE",
                        step.roleCode(), null, step.approvalMode(), null, null,
                        step.conditionOperator(), step.conditionAmount(),
                        step.conditionExpression()))
                .toList();
        return new ApprovalDtos.DefinitionRequest(code, request.name(), request.bizType(),
                request.minAmount(), request.enabled() == null ? 1 : request.enabled(),
                request.remark(), steps);
    }

    private ApprovalDtos.LegacyFlowView legacyFlowView(ApprovalDtos.DefinitionView view) {
        List<ApprovalDtos.LegacyFlowStepView> steps = view.steps().stream()
                .map(step -> new ApprovalDtos.LegacyFlowStepView(step.id(), step.seq(),
                        step.approverRef(), null, step.approvalMode(),
                        step.conditionOperator(), step.conditionAmount(),
                        step.conditionExpression()))
                .toList();
        return new ApprovalDtos.LegacyFlowView(view.id(), view.bizType(), view.name(),
                view.minAmount(), view.status(), view.remark(), null, steps);
    }

    public PageResult<ApprovalDtos.LegacyInstanceView> legacyInstances(ApprovalQuery query) {
        PageResult<ApprovalDtos.InstanceView> page = instances(query);
        List<ApprovalDtos.LegacyInstanceView> records = page.records().stream()
                .map(this::legacyInstanceView).toList();
        return new PageResult<>(records, page.total(), page.current(), page.size());
    }

    public ApprovalDtos.LegacyInstanceView legacyInstance(long id) {
        return legacyInstanceView(instance(id));
    }

    @Transactional
    public void legacyApprove(long instanceId, String comment) {
        decideInstance(instanceId, true, comment);
    }

    @Transactional
    public void legacyReject(long instanceId, String comment) {
        decideInstance(instanceId, false, comment);
    }

    @Transactional
    public int legacyBatchDecide(List<Long> instanceIds, boolean approve, String comment) {
        List<Long> ids = instanceIds == null ? List.of() : instanceIds.stream()
                .filter(java.util.Objects::nonNull).distinct().toList();
        for (Long instanceId : ids) {
            decideInstance(instanceId, approve, comment);
        }
        return ids.size();
    }

    private void decideInstance(long instanceId, boolean approve, String comment) {
        long taskId = currentTaskForActor(instanceId);
        if (approve) {
            approve(taskId, comment);
        } else {
            reject(taskId, comment);
        }
    }

    private long currentTaskForActor(long instanceId) {
        List<Map<String, Object>> pending = jdbc.queryForList("""
                SELECT id, approver_type, approver_ref, approver_id
                FROM appr_task
                WHERE tenant_id = ? AND instance_id = ? AND status = 'PENDING'
                  AND deleted_at IS NULL
                ORDER BY step_seq, id
                """, TenantContext.tenantId(), instanceId);
        for (Map<String, Object> row : pending) {
            if (canAct(row)) {
                return ((Number) row.get("id")).longValue();
            }
        }
        throw BizException.forbidden("当前用户无权审批该实例");
    }

    private ApprovalDtos.LegacyInstanceView legacyInstanceView(
            ApprovalDtos.InstanceView view) {
        List<Long> userIds = new ArrayList<>();
        addUserId(userIds, view.applicantId());
        view.tasks().forEach(task -> addUserId(userIds, task.approverId()));
        Map<String, String> names = userDirectory.names(userIds);
        List<ApprovalDtos.LegacyTaskView> tasks = view.tasks().stream()
                .map(task -> new ApprovalDtos.LegacyTaskView(task.id(), task.stepSeq(),
                        task.approverRef(), task.approvalMode(), task.status(),
                        task.approverId(),
                        task.approverId() == null ? null : names.get(task.approverId()),
                        task.comment(), task.actionAt()))
                .toList();
        long instanceId = Long.parseLong(view.id());
        return new ApprovalDtos.LegacyInstanceView(view.id(), view.bizType(), view.bizId(),
                view.bizNo(), view.title(), view.amount(), view.applicantId(),
                view.applicantId() == null ? null : names.get(view.applicantId()),
                view.status(), view.currentStep(), applicableCount(instanceId),
                view.createdAt(), view.finishedAt(), canApproveInstance(instanceId), tasks);
    }

    private void addUserId(List<Long> ids, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        try {
            ids.add(Long.parseLong(value));
        } catch (NumberFormatException ignored) {
            // Ignore malformed ids; names are presentational only.
        }
    }

    private int applicableCount(long instanceId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT definition_id, biz_type, biz_no, amount, payload
                FROM appr_instance WHERE id = ? AND tenant_id = ?
                """, instanceId, TenantContext.tenantId());
        if (rows.isEmpty()) {
            return 0;
        }
        Map<String, Object> row = rows.get(0);
        long definitionId = ((Number) row.get("definition_id")).longValue();
        BigDecimal amount = row.get("amount") instanceof BigDecimal value
                ? value : BigDecimal.ZERO;
        Map<String, String> payload = payloadFields((String) row.get("payload"));
        return (int) steps(definitionId).stream()
                .filter(step -> matches(step, (String) row.get("biz_type"),
                        (String) row.get("biz_no"), amount, payload))
                .count();
    }

    private boolean canApproveInstance(long instanceId) {
        List<Map<String, Object>> pending = jdbc.queryForList("""
                SELECT approver_type, approver_ref, approver_id
                FROM appr_task
                WHERE tenant_id = ? AND instance_id = ? AND status = 'PENDING'
                  AND deleted_at IS NULL
                """, TenantContext.tenantId(), instanceId);
        return pending.stream().anyMatch(this::canAct);
    }

    private boolean canAct(Map<String, Object> task) {
        String userId = String.valueOf(TenantContext.userId());
        List<String> roles = TenantContext.require().roles();
        boolean superUser = roles.contains("R_SUPER");
        Object approverId = task.get("approver_id");
        if (approverId != null) {
            return userId.equals(String.valueOf(((Number) approverId).longValue())) || superUser;
        }
        String type = String.valueOf(task.get("approver_type"));
        String ref = task.get("approver_ref") == null ? "" : String.valueOf(task.get("approver_ref"));
        if ("USER".equals(type)) {
            return userId.equals(ref) || superUser;
        }
        return ("ROLE".equals(type) && roles.contains(ref)) || superUser;
    }

    private record DefinitionRecord(long id, String code, String bizType) {
    }

    private record StepRecord(int seq, String name, String approverType, String approverRef,
                              String approvalMode, BigDecimal approvalRatio, Integer approvalCount,
                              String conditionOperator,
                              BigDecimal conditionAmount, String conditionExpression) {
    }

    private record TaskRecord(long id, long instanceId, long definitionId, int stepSeq,
                              String approverType, String approverRef, String status,
                              String approvalMode, Integer requiredApprovals, Long approverId,
                              String bizType, Long bizId, String bizNo, BigDecimal amount,
                              String payload) {
    }

    private record PendingTask(long id, String approverType, String approverRef,
                               Long approverId) {
    }
}
