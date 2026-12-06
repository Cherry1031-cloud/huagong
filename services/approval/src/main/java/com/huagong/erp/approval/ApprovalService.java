package com.huagong.erp.approval;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.outbox.OutboxWriter;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class ApprovalService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public ApprovalService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                           ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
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
                        rs.getInt("status"), rs.getString("remark")));
        return new PageResult<>(records, total == null ? 0 : total, query.getPage(), query.getSize());
    }

    public ApprovalDtos.DefinitionView definition(long id) {
        List<ApprovalDtos.DefinitionView> rows = jdbc.query("""
                SELECT * FROM appr_definition
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> definitionView(rs.getLong("id"), rs.getString("code"),
                rs.getString("name"), rs.getString("biz_type"), rs.getInt("status"),
                rs.getString("remark")), id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("审批流不存在");
        }
        return rows.get(0);
    }

    @Transactional
    public long createDefinition(ApprovalDtos.DefinitionRequest request) {
        long id = ids.next();
        jdbc.update("""
                INSERT INTO appr_definition
                    (id, tenant_id, code, name, biz_type, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), request.code(), request.name(),
                request.bizType(), request.status() == null ? 1 : request.status(),
                request.remark());
        writeSteps(id, request.steps());
        event("APPROVAL_DEFINITION", id, "approval_definition.created",
                Map.of("id", String.valueOf(id), "code", request.code()));
        return id;
    }

    @Transactional
    public void updateDefinition(long id, ApprovalDtos.DefinitionRequest request) {
        int updated = jdbc.update("""
                UPDATE appr_definition SET code = ?, name = ?, biz_type = ?, status = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.code(), request.name(), request.bizType(),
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

    private void writeSteps(long definitionId, List<ApprovalDtos.StepRequest> steps) {
        int index = 1;
        for (var step : steps) {
            jdbc.update("""
                    INSERT INTO appr_definition_step
                        (id, tenant_id, definition_id, seq, name, approver_type, approver_ref,
                         remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), definitionId,
                    step.seq() == null ? index : step.seq(), step.name(),
                    step.approverType().toUpperCase(), step.approverRef(), step.remark());
            index++;
        }
    }

    private ApprovalDtos.DefinitionView definitionView(long id, String code, String name,
                                                       String bizType, int status,
                                                       String remark) {
        List<ApprovalDtos.StepView> steps = jdbc.query("""
                SELECT * FROM appr_definition_step
                WHERE tenant_id = ? AND definition_id = ? AND deleted_at IS NULL ORDER BY seq
                """, (rs, rowNum) -> new ApprovalDtos.StepView(
                String.valueOf(rs.getLong("id")), rs.getInt("seq"), rs.getString("name"),
                rs.getString("approver_type"), rs.getString("approver_ref"),
                rs.getString("remark")), TenantContext.tenantId(), id);
        return new ApprovalDtos.DefinitionView(String.valueOf(id), code, name, bizType,
                status, remark, steps);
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
        DefinitionRecord definition = definitions.get(0);
        List<StepRecord> steps = steps(definition.id());
        if (steps.isEmpty()) {
            throw BizException.conflict("审批流没有配置步骤");
        }
        long id = ids.next();
        StepRecord first = steps.get(0);
        jdbc.update("""
                INSERT INTO appr_instance
                    (id, tenant_id, definition_id, biz_type, biz_id, biz_no, title,
                     applicant_id, status, current_step, submitted_at, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, NOW(3), ?)
                """, id, TenantContext.tenantId(), definition.id(), definition.bizType(),
                request.bizId(), request.bizNo(), request.title(), TenantContext.userId(),
                first.seq(), request.remark());
        createTask(id, first);
        event("APPROVAL_INSTANCE", id, "approval_instance.submitted", Map.of(
                "id", String.valueOf(id), "bizType", definition.bizType(),
                "bizId", request.bizId() == null ? "" : String.valueOf(request.bizId()),
                "title", request.title()));
        return id;
    }

    private void createTask(long instanceId, StepRecord step) {
        jdbc.update("""
                INSERT INTO appr_task
                    (id, tenant_id, instance_id, step_seq, step_name, approver_type,
                     approver_ref, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING')
                """, ids.next(), TenantContext.tenantId(), instanceId, step.seq(), step.name(),
                step.approverType(), step.approverRef());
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
                rs.getString("biz_no"), rs.getString("title"),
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
                base.bizId(), base.bizNo(), base.title(), base.applicantId(), base.status(),
                base.currentStep(), base.submittedAt(), base.finishedAt(), base.createdAt(),
                taskViews(id));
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
                null, null, String.valueOf(rs.getLong("applicant_id")), rs.getString("status"),
                rs.getInt("current_step"), null, null, null, List.of()),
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
            where.append(" AND ((t.approver_type = 'USER' AND t.approver_ref = :userId)");
            params.addValue("userId", String.valueOf(TenantContext.userId()));
            if (!roles.isEmpty()) {
                where.append(" OR (t.approver_type = 'ROLE' AND t.approver_ref IN (:roles))");
                params.addValue("roles", roles);
            }
            where.append(")");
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
        jdbc.update("""
                UPDATE appr_task SET status = 'APPROVED', action_at = NOW(3), comment = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'PENDING'
                """, comment, taskId, TenantContext.tenantId());
        List<StepRecord> next = jdbc.query("""
                SELECT * FROM appr_definition_step
                WHERE tenant_id = ? AND definition_id = ? AND seq > ?
                  AND deleted_at IS NULL ORDER BY seq LIMIT 1
                """, (rs, rowNum) -> new StepRecord(rs.getInt("seq"), rs.getString("name"),
                rs.getString("approver_type"), rs.getString("approver_ref")),
                TenantContext.tenantId(), task.definitionId(), task.stepSeq());
        if (next.isEmpty()) {
            jdbc.update("""
                    UPDATE appr_instance SET status = 'APPROVED', finished_at = NOW(3),
                        updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, task.instanceId(), TenantContext.tenantId());
            event("APPROVAL_INSTANCE", task.instanceId(), "approval_instance.approved",
                    Map.of("id", String.valueOf(task.instanceId()),
                            "bizType", task.bizType(),
                            "bizId", task.bizId() == null ? "" : String.valueOf(task.bizId())));
        } else {
            StepRecord step = next.get(0);
            createTask(task.instanceId(), step);
            jdbc.update("""
                    UPDATE appr_instance SET current_step = ?, updated_at = NOW(3)
                    WHERE id = ? AND tenant_id = ?
                    """, step.seq(), task.instanceId(), TenantContext.tenantId());
            event("APPROVAL_INSTANCE", task.instanceId(), "approval_task.approved",
                    Map.of("id", String.valueOf(task.instanceId()),
                            "step", step.seq()));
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
    }

    private void authorize(TaskRecord task) {
        String userId = String.valueOf(TenantContext.userId());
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

    private TaskRecord requireTask(long id) {
        List<TaskRecord> rows = jdbc.query("""
                SELECT t.*, i.definition_id, i.biz_type, i.biz_id
                FROM appr_task t
                JOIN appr_instance i ON i.id = t.instance_id AND i.tenant_id = t.tenant_id
                WHERE t.id = ? AND t.tenant_id = ? AND t.deleted_at IS NULL
                """, (rs, rowNum) -> new TaskRecord(rs.getLong("id"),
                rs.getLong("instance_id"), rs.getLong("definition_id"),
                rs.getInt("step_seq"), rs.getString("approver_type"),
                rs.getString("approver_ref"), rs.getString("status"),
                rs.getString("biz_type"), rs.getObject("biz_id", Long.class)),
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
                rs.getString("approver_type"), rs.getString("approver_ref")),
                TenantContext.tenantId(), definitionId);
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

    private record DefinitionRecord(long id, String code, String bizType) {
    }

    private record StepRecord(int seq, String name, String approverType, String approverRef) {
    }

    private record TaskRecord(long id, long instanceId, long definitionId, int stepSeq,
                              String approverType, String approverRef, String status,
                              String bizType, Long bizId) {
    }
}
