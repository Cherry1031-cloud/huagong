package com.huagong.erp.manufacturing;

import com.huagong.erp.common.api.BizException;
import com.huagong.erp.common.id.IdGenerator;
import com.huagong.erp.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class ManufacturingExtensionService {

    private final JdbcTemplate jdbc;
    private final IdGenerator ids;

    public ManufacturingExtensionService(JdbcTemplate jdbc, IdGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public List<ManufacturingExtensionDtos.RoutingView> routings(String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM mfg_routing WHERE tenant_id = ? AND deleted_at IS NULL
                """);
        List<Object> args = new java.util.ArrayList<>();
        args.add(TenantContext.tenantId());
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (code LIKE ? OR name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), (rs, rowNum) -> new ManufacturingExtensionDtos.RoutingView(
                String.valueOf(rs.getLong("id")), rs.getString("code"), rs.getString("name"),
                rs.getObject("product_id") == null ? null : String.valueOf(rs.getLong("product_id")),
                rs.getString("version"), rs.getString("status"), rs.getString("remark"),
                steps(rs.getLong("id"))), args.toArray());
    }

    @Transactional
    public long createRouting(ManufacturingExtensionDtos.RoutingRequest request) {
        String code = request.code().trim();
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_routing"
                + " WHERE tenant_id = ? AND code = ?", Long.class, TenantContext.tenantId(), code);
        if (count != null && count > 0) {
            throw BizException.conflict("工艺路线编号已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO mfg_routing
                    (id, tenant_id, code, name, product_id, version, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                """, id, TenantContext.tenantId(), code, request.name(), request.productId(),
                StringUtils.hasText(request.version()) ? request.version() : "V1",
                request.remark());
        insertSteps(id, request.steps());
        return id;
    }

    @Transactional
    public void updateRouting(long id, ManufacturingExtensionDtos.RoutingRequest request) {
        requireRouting(id);
        jdbc.update("""
                UPDATE mfg_routing SET code = ?, name = ?, product_id = ?, version = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, request.code(), request.name(), request.productId(),
                StringUtils.hasText(request.version()) ? request.version() : "V1",
                request.remark(), id, TenantContext.tenantId());
        jdbc.update("DELETE FROM mfg_routing_step WHERE tenant_id = ? AND routing_id = ?",
                TenantContext.tenantId(), id);
        insertSteps(id, request.steps());
    }

    @Transactional
    public void deleteRouting(long id) {
        requireRouting(id);
        jdbc.update("UPDATE mfg_routing SET deleted_at = NOW(3) WHERE id = ? AND tenant_id = ?",
                id, TenantContext.tenantId());
    }

    @Transactional
    public void schedule(long workOrderId, ManufacturingExtensionDtos.ScheduleRequest request) {
        requireWorkOrder(workOrderId);
        if (request.plannedStart() != null && request.plannedEnd() != null
                && request.plannedEnd().isBefore(request.plannedStart())) {
            throw BizException.badRequest("计划结束不能早于计划开始");
        }
        int priority = request.priority() == null ? 5 : request.priority();
        if (priority < 1 || priority > 9) {
            throw BizException.badRequest("优先级必须在 1-9");
        }
        jdbc.update("""
                UPDATE mfg_work_order SET planned_start = COALESCE(?, planned_start),
                    planned_end = COALESCE(?, planned_end), priority = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, request.plannedStart(), request.plannedEnd(), priority,
                workOrderId, TenantContext.tenantId());
    }

    public List<ManufacturingExtensionDtos.OutsourcingView> outsourcing(long workOrderId) {
        requireWorkOrder(workOrderId);
        return jdbc.query("""
                SELECT * FROM mfg_outsourcing WHERE tenant_id = ? AND work_order_id = ?
                ORDER BY created_at
                """, (rs, rowNum) -> new ManufacturingExtensionDtos.OutsourcingView(
                String.valueOf(rs.getLong("id")), String.valueOf(rs.getLong("work_order_id")),
                rs.getString("operation"), rs.getString("supplier_name"),
                rs.getBigDecimal("quantity"), rs.getBigDecimal("price"),
                rs.getString("status"), rs.getString("remark")),
                TenantContext.tenantId(), workOrderId);
    }

    @Transactional
    public long createOutsourcing(long workOrderId, ManufacturingExtensionDtos.OutsourcingRequest request) {
        requireWorkOrder(workOrderId);
        if (request.quantity().signum() <= 0) {
            throw BizException.badRequest("委外数量必须大于 0");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO mfg_outsourcing
                    (id, tenant_id, work_order_id, operation, supplier_name, quantity, price, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, TenantContext.tenantId(), workOrderId, request.operation(),
                request.supplierName(), request.quantity(),
                request.price() == null ? BigDecimal.ZERO : request.price(), request.remark());
        return id;
    }

    @Transactional
    public void setOutsourcingStatus(long id, String status) {
        if (!List.of("OPEN", "SENT", "RECEIVED", "CLOSED").contains(status)) {
            throw BizException.badRequest("委外状态不合法");
        }
        int updated = jdbc.update("""
                UPDATE mfg_outsourcing SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, status, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.notFound("委外单不存在");
        }
    }

    @Transactional
    public void recordCosts(long workOrderId, ManufacturingExtensionDtos.CostRequest request) {
        requireWorkOrder(workOrderId);
        BigDecimal material = nonNegative(request.materialCost());
        BigDecimal labor = nonNegative(request.laborCost());
        BigDecimal overhead = nonNegative(request.overheadCost());
        jdbc.update("""
                UPDATE mfg_work_order SET material_cost = ?, labor_cost = ?,
                    overhead_cost = ?, total_cost = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, material, labor, overhead, material.add(labor).add(overhead),
                workOrderId, TenantContext.tenantId());
    }

    @Transactional
    public void linkBatch(long workOrderId, ManufacturingExtensionDtos.BatchLinkRequest request) {
        requireWorkOrder(workOrderId);
        if (request.quantity().signum() <= 0) {
            throw BizException.badRequest("批次关联数量必须大于 0");
        }
        jdbc.update("""
                INSERT INTO mfg_batch_link
                    (id, tenant_id, work_order_id, source_batch_no, finished_batch_no, quantity)
                VALUES (?, ?, ?, ?, ?, ?)
                """, ids.next(), TenantContext.tenantId(), workOrderId,
                request.sourceBatchNo(), request.finishedBatchNo(), request.quantity());
        jdbc.update("""
                UPDATE mfg_work_order SET source_batch_no = ?, finished_batch_no = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, request.sourceBatchNo(), request.finishedBatchNo(),
                workOrderId, TenantContext.tenantId());
    }

    private List<ManufacturingExtensionDtos.RoutingStepRequest> steps(long routingId) {
        return jdbc.query("""
                SELECT * FROM mfg_routing_step WHERE tenant_id = ? AND routing_id = ?
                ORDER BY step_no
                """, (rs, rowNum) -> new ManufacturingExtensionDtos.RoutingStepRequest(
                rs.getInt("step_no"), rs.getString("name"), rs.getString("work_center"),
                rs.getBigDecimal("setup_minutes"), rs.getBigDecimal("run_minutes_unit")),
                TenantContext.tenantId(), routingId);
    }

    private void insertSteps(long routingId, List<ManufacturingExtensionDtos.RoutingStepRequest> steps) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (ManufacturingExtensionDtos.RoutingStepRequest step : steps) {
            if (!seen.add(step.stepNo())) {
                throw BizException.badRequest("工序号不能重复");
            }
            jdbc.update("""
                    INSERT INTO mfg_routing_step
                        (id, tenant_id, routing_id, step_no, name, work_center,
                         setup_minutes, run_minutes_unit)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), routingId, step.stepNo(),
                    step.name(), step.workCenter(), nonNegative(step.setupMinutes()),
                    nonNegative(step.runMinutesUnit()));
        }
    }

    private void requireRouting(long id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_routing"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                Long.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("工艺路线不存在");
        }
    }

    private void requireWorkOrder(long id) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_work_order"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                Long.class, id, TenantContext.tenantId());
        if (count == null || count == 0) {
            throw BizException.notFound("生产工单不存在");
        }
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        if (amount.signum() < 0) {
            throw BizException.badRequest("金额不能为负");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
