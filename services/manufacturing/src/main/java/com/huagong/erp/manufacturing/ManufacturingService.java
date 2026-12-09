package com.huagong.erp.manufacturing;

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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class ManufacturingService {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final IdGenerator ids;
    private final OutboxWriter outbox;
    private final ObjectMapper json;

    public ManufacturingService(JdbcTemplate jdbc, IdGenerator ids, OutboxWriter outbox,
                                ObjectMapper json) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.ids = ids;
        this.outbox = outbox;
        this.json = json;
    }

    // ------------------------------------------------------------------- BOMs

    public PageResult<ManufacturingDtos.BomView> boms(ManufacturingQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR product_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM mfg_bom" + where,
                params, Long.class);
        List<ManufacturingDtos.BomView> records = named.query("SELECT * FROM mfg_bom" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> bomRow(rs, List.of()));
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    public ManufacturingDtos.BomView bom(long id) {
        List<ManufacturingDtos.BomItemView> items = jdbc.query(
                "SELECT * FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ? ORDER BY id",
                (rs, rowNum) -> new ManufacturingDtos.BomItemView(
                        String.valueOf(rs.getLong("id")),
                        rs.getObject("component_id") == null ? null
                                : String.valueOf(rs.getLong("component_id")),
                        rs.getString("component_name"), rs.getBigDecimal("quantity"),
                        rs.getBigDecimal("loss_rate"), rs.getString("remark")),
                TenantContext.tenantId(), id);
        return jdbc.query("SELECT * FROM mfg_bom"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> bomRow(rs, items), id, TenantContext.tenantId())
                .stream().findFirst()
                .orElseThrow(() -> BizException.notFound("BOM 不存在"));
    }

    @Transactional
    public long createBom(ManufacturingDtos.BomRequest request) {
        validateItems(request.items());
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_bom"
                        + " WHERE tenant_id = ? AND code = ?",
                Integer.class, TenantContext.tenantId(), request.code());
        if (existing != null && existing > 0) {
            throw BizException.conflict("BOM 编号已存在");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO mfg_bom
                    (id, tenant_id, code, product_id, product_name, version, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?)
                """, id, TenantContext.tenantId(), request.code(), request.productId(),
                request.productName(), request.version(), request.remark());
        insertItems(id, request.items());
        event("BOM", id, "bom.created", Map.of("id", String.valueOf(id)));
        return id;
    }

    @Transactional
    public void updateBom(long id, ManufacturingDtos.BomRequest request) {
        validateItems(request.items());
        Integer updated = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_bom"
                        + " WHERE id = ? AND tenant_id = ? AND status = 'DRAFT'"
                        + " AND deleted_at IS NULL",
                Integer.class, id, TenantContext.tenantId());
        if (updated == null || updated == 0) {
            throw BizException.conflict("只有草稿 BOM 可以修改");
        }
        jdbc.update("""
                UPDATE mfg_bom SET code = ?, product_id = ?, product_name = ?,
                    version = ?, remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, request.code(), request.productId(), request.productName(),
                request.version(), request.remark(), id, TenantContext.tenantId());
        jdbc.update("DELETE FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ?",
                TenantContext.tenantId(), id);
        insertItems(id, request.items());
    }

    @Transactional
    public void activateBom(long id) {
        BomRecord bom = requireBom(id);
        Integer items = jdbc.queryForObject("SELECT COUNT(*) FROM mfg_bom_item"
                        + " WHERE tenant_id = ? AND bom_id = ?",
                Integer.class, TenantContext.tenantId(), id);
        if (items == null || items == 0) {
            throw BizException.badRequest("BOM 至少需要一个物料");
        }
        int updated = jdbc.update("""
                UPDATE mfg_bom SET status = 'ACTIVE', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("BOM 状态不允许启用");
        }
        if (bom.productId() != null) {
            jdbc.update("""
                    UPDATE mfg_bom SET status = 'INACTIVE', updated_at = NOW(3)
                    WHERE tenant_id = ? AND product_id = ? AND id <> ?
                      AND status = 'ACTIVE' AND deleted_at IS NULL
                    """, TenantContext.tenantId(), bom.productId(), id);
        }
        event("BOM", id, "bom.activated", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void deactivateBom(long id) {
        int updated = jdbc.update("""
                UPDATE mfg_bom SET status = 'INACTIVE', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("BOM 状态不允许停用");
        }
        event("BOM", id, "bom.deactivated", Map.of("id", String.valueOf(id)));
    }

    // ------------------------------------------------------------- work orders

    public PageResult<ManufacturingDtos.WorkOrderView> workOrders(ManufacturingQuery query) {
        MapSqlParameterSource params = params(query);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = :tenantId"
                + " AND deleted_at IS NULL");
        if (StringUtils.hasText(query.getKeyword())) {
            where.append(" AND (code LIKE :keyword OR product_name LIKE :keyword)");
            params.addValue("keyword", "%" + query.getKeyword().trim() + "%");
        }
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND status = :status");
            params.addValue("status", query.getStatus());
        }
        Long total = named.queryForObject("SELECT COUNT(*) FROM mfg_work_order" + where,
                params, Long.class);
        List<ManufacturingDtos.WorkOrderView> records = named.query(
                "SELECT * FROM mfg_work_order" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, (rs, rowNum) -> workOrderRow(rs, List.of()));
        return new PageResult<>(records, total == null ? 0 : total,
                query.getPage(), query.getSize());
    }

    public ManufacturingDtos.WorkOrderView workOrder(long id) {
        List<ManufacturingDtos.WorkOrderMaterialView> materials = jdbc.query(
                "SELECT * FROM mfg_work_order_material"
                        + " WHERE tenant_id = ? AND work_order_id = ? ORDER BY id",
                (rs, rowNum) -> new ManufacturingDtos.WorkOrderMaterialView(
                        String.valueOf(rs.getLong("id")),
                        rs.getObject("component_id") == null ? null
                                : String.valueOf(rs.getLong("component_id")),
                        rs.getString("component_name"),
                        rs.getBigDecimal("required_quantity"),
                        rs.getBigDecimal("issued_quantity")),
                TenantContext.tenantId(), id);
        return jdbc.query("SELECT * FROM mfg_work_order"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> workOrderRow(rs, materials), id, TenantContext.tenantId())
                .stream().findFirst()
                .orElseThrow(() -> BizException.notFound("生产工单不存在"));
    }

    @Transactional
    public long createWorkOrder(ManufacturingDtos.WorkOrderRequest request) {
        if (request.plannedQuantity().signum() <= 0) {
            throw BizException.badRequest("计划数量必须大于 0");
        }
        BomRecord bom = requireBom(request.bomId());
        if (!"ACTIVE".equals(bom.status())) {
            throw BizException.conflict("只有已启用的 BOM 可以下达工单");
        }
        long id = ids.next();
        jdbc.update("""
                INSERT INTO mfg_work_order
                    (id, tenant_id, code, bom_id, product_id, product_name,
                     planned_quantity, completed_quantity, status,
                     planned_start, planned_end, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, 'DRAFT', ?, ?, ?)
                """, id, TenantContext.tenantId(), "WO" + id, bom.id(), bom.productId(),
                bom.productName(), request.plannedQuantity(), request.plannedStart(),
                request.plannedEnd(), request.remark());
        event("WORK_ORDER", id, "work_order.created", Map.of(
                "id", String.valueOf(id), "bomId", String.valueOf(bom.id())));
        return id;
    }

    @Transactional
    public void releaseWorkOrder(long id) {
        WorkOrderRecord order = requireWorkOrder(id);
        if (!"DRAFT".equals(order.status())) {
            throw BizException.conflict("只有草稿工单可以下达");
        }
        List<BomItemRecord> items = explode(order.bomId(), BigDecimal.ONE, 0);
        if (items.isEmpty()) {
            throw BizException.conflict("BOM 没有物料，无法下达工单");
        }
        jdbc.update("DELETE FROM mfg_work_order_material"
                        + " WHERE tenant_id = ? AND work_order_id = ?",
                TenantContext.tenantId(), id);
        for (BomItemRecord item : items) {
            BigDecimal required = order.plannedQuantity().multiply(item.quantity())
                    .setScale(4, RoundingMode.HALF_UP);
            jdbc.update("""
                    INSERT INTO mfg_work_order_material
                        (id, tenant_id, work_order_id, component_id, component_name,
                         required_quantity, issued_quantity)
                    VALUES (?, ?, ?, ?, ?, ?, 0)
                    """, ids.next(), TenantContext.tenantId(), id, item.componentId(),
                    item.componentName(), required);
        }
        transitionWorkOrder(id, "DRAFT", "RELEASED");
        event("WORK_ORDER", id, "work_order.released", Map.of("id", String.valueOf(id)));
    }

    public List<ManufacturingDtos.ExplodedItemView> explodedBom(long bomId, BigDecimal quantity) {
        BigDecimal multiplier = quantity == null || quantity.signum() <= 0
                ? BigDecimal.ONE : quantity;
        return explode(bomId, multiplier, 0).stream()
                .map(item -> new ManufacturingDtos.ExplodedItemView(
                        item.componentId() == null ? null : String.valueOf(item.componentId()),
                        item.componentName(), item.quantity(), item.level(), null))
                .toList();
    }

    @Transactional
    public void startWorkOrder(long id) {
        transitionWorkOrder(id, "RELEASED", "IN_PROGRESS");
        event("WORK_ORDER", id, "work_order.started", Map.of("id", String.valueOf(id)));
    }

    @Transactional
    public void issueMaterial(long id, ManufacturingDtos.IssueRequest request) {
        WorkOrderRecord order = requireWorkOrder(id);
        if (!"IN_PROGRESS".equals(order.status())) {
            throw BizException.conflict("只有生产中的工单可以领料");
        }
        if (request.quantity().signum() <= 0) {
            throw BizException.badRequest("领料数量必须大于 0");
        }
        List<MaterialRecord> materials = jdbc.query(
                "SELECT * FROM mfg_work_order_material"
                        + " WHERE tenant_id = ? AND work_order_id = ? AND component_id = ?",
                (rs, rowNum) -> new MaterialRecord(rs.getLong("id"),
                        rs.getBigDecimal("required_quantity"),
                        rs.getBigDecimal("issued_quantity")),
                TenantContext.tenantId(), id, request.componentId());
        if (materials.isEmpty()) {
            throw BizException.notFound("该工单没有此物料");
        }
        MaterialRecord material = materials.get(0);
        BigDecimal remaining = material.requiredQuantity().subtract(material.issuedQuantity());
        if (request.quantity().compareTo(remaining) > 0) {
            throw BizException.conflict("领料数量超出需求数量");
        }
        jdbc.update("""
                INSERT INTO mfg_material_issue
                    (id, tenant_id, work_order_id, component_id, quantity, remark)
                VALUES (?, ?, ?, ?, ?, ?)
                """, ids.next(), TenantContext.tenantId(), id, request.componentId(),
                request.quantity(), request.remark());
        jdbc.update("UPDATE mfg_work_order_material SET issued_quantity = ?"
                        + " WHERE id = ? AND tenant_id = ?",
                material.issuedQuantity().add(request.quantity()), material.id(),
                TenantContext.tenantId());
        event("WORK_ORDER", id, "work_order.material_issued", Map.of(
                "id", String.valueOf(id), "componentId",
                String.valueOf(request.componentId()), "quantity", request.quantity()));
    }

    @Transactional
    public void completeWorkOrder(long id, ManufacturingDtos.CompleteRequest request) {
        WorkOrderRecord order = requireWorkOrder(id);
        if (!"IN_PROGRESS".equals(order.status())) {
            throw BizException.conflict("只有生产中的工单可以完工");
        }
        if (request.completedQuantity().signum() <= 0
                || request.completedQuantity().compareTo(order.plannedQuantity()) > 0) {
            throw BizException.badRequest("完工数量必须在 0 与计划数量之间");
        }
        int updated = jdbc.update("""
                UPDATE mfg_work_order SET status = 'COMPLETED', completed_quantity = ?,
                    updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'IN_PROGRESS'
                """, request.completedQuantity(), id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("工单状态已变化，请刷新");
        }
        if (StringUtils.hasText(order.sourceBatchNo())
                && StringUtils.hasText(order.finishedBatchNo())) {
            jdbc.update("""
                    INSERT INTO mfg_batch_link
                        (id, tenant_id, work_order_id, source_batch_no, finished_batch_no, quantity)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), id,
                    order.sourceBatchNo(), order.finishedBatchNo(),
                    request.completedQuantity());
        }
        event("WORK_ORDER", id, "work_order.completed", Map.of(
                "id", String.valueOf(id), "completedQuantity", request.completedQuantity()));
    }

    @Transactional
    public void cancelWorkOrder(long id) {
        int updated = jdbc.update("""
                UPDATE mfg_work_order SET status = 'CANCELLED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status IN ('DRAFT', 'RELEASED')
                  AND deleted_at IS NULL
                """, id, TenantContext.tenantId());
        if (updated == 0) {
            throw BizException.conflict("工单状态不允许取消");
        }
        event("WORK_ORDER", id, "work_order.cancelled", Map.of("id", String.valueOf(id)));
    }

    private void transitionWorkOrder(long id, String from, String to) {
        int updated = jdbc.update("""
                UPDATE mfg_work_order SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = ? AND deleted_at IS NULL
                """, to, id, TenantContext.tenantId(), from);
        if (updated == 0) {
            throw BizException.conflict("工单状态不允许该操作");
        }
    }

    // ----------------------------------------------------------------- helpers

    private void validateItems(List<ManufacturingDtos.BomItemRequest> items) {
        for (ManufacturingDtos.BomItemRequest item : items) {
            if (item.quantity() == null || item.quantity().signum() <= 0) {
                throw BizException.badRequest("BOM 物料数量必须大于 0");
            }
            if (item.lossRate() != null && item.lossRate().signum() < 0) {
                throw BizException.badRequest("损耗率不能为负数");
            }
        }
    }

    private void insertItems(long bomId, List<ManufacturingDtos.BomItemRequest> items) {
        for (ManufacturingDtos.BomItemRequest item : items) {
            jdbc.update("""
                    INSERT INTO mfg_bom_item
                        (id, tenant_id, bom_id, component_id, sub_bom_id, component_name,
                         quantity, loss_rate, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ids.next(), TenantContext.tenantId(), bomId,
                    item.componentId(), item.subBomId(), item.componentName(), item.quantity(),
                    nz(item.lossRate()), item.remark());
        }
    }

    private BomRecord requireBom(long id) {
        List<BomRecord> rows = jdbc.query(
                "SELECT id, product_id, product_name, status FROM mfg_bom"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> new BomRecord(rs.getLong("id"),
                        rs.getObject("product_id") == null ? null
                                : rs.getLong("product_id"),
                        rs.getString("product_name"), rs.getString("status")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("BOM 不存在");
        }
        return rows.get(0);
    }

    private WorkOrderRecord requireWorkOrder(long id) {
        List<WorkOrderRecord> rows = jdbc.query(
                "SELECT id, bom_id, planned_quantity, status, source_batch_no, finished_batch_no"
                        + " FROM mfg_work_order"
                        + " WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL",
                (rs, rowNum) -> new WorkOrderRecord(rs.getLong("id"),
                        rs.getLong("bom_id"), rs.getBigDecimal("planned_quantity"),
                        rs.getString("status"), rs.getString("source_batch_no"),
                        rs.getString("finished_batch_no")),
                id, TenantContext.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("生产工单不存在");
        }
        return rows.get(0);
    }

    private List<BomItemRecord> explode(long bomId, BigDecimal factor, int level) {
        if (level > 5) {
            throw BizException.badRequest("BOM 层级超过 5 层，可能存在循环引用");
        }
        List<BomItemRecord> rows = jdbc.query(
                "SELECT * FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ? ORDER BY id",
                (rs, rowNum) -> {
                    BigDecimal quantity = rs.getBigDecimal("quantity")
                            .multiply(BigDecimal.ONE.add(nz(rs.getBigDecimal("loss_rate"))))
                            .multiply(factor)
                            .setScale(4, RoundingMode.HALF_UP);
                    return new BomItemRecord(rs.getLong("id"),
                            rs.getObject("component_id") == null ? null
                                    : rs.getLong("component_id"),
                            rs.getString("component_name"), quantity,
                            rs.getBigDecimal("loss_rate"),
                            rs.getObject("sub_bom_id") == null ? null
                                    : rs.getLong("sub_bom_id"), level);
                }, TenantContext.tenantId(), bomId);
        List<BomItemRecord> result = new java.util.ArrayList<>();
        for (BomItemRecord row : rows) {
            result.add(row);
            if (row.subBomId() != null) {
                result.addAll(explode(row.subBomId(), row.quantity(), level + 1));
            }
        }
        return result;
    }

    private ManufacturingDtos.BomView bomRow(java.sql.ResultSet rs,
                                             List<ManufacturingDtos.BomItemView> items)
            throws java.sql.SQLException {
        return new ManufacturingDtos.BomView(
                String.valueOf(rs.getLong("id")), rs.getString("code"),
                rs.getObject("product_id") == null ? null
                        : String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getString("version"),
                rs.getString("status"), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class), items);
    }

    private ManufacturingDtos.WorkOrderView workOrderRow(
            java.sql.ResultSet rs, List<ManufacturingDtos.WorkOrderMaterialView> materials)
            throws java.sql.SQLException {
        return new ManufacturingDtos.WorkOrderView(
                String.valueOf(rs.getLong("id")), rs.getString("code"),
                String.valueOf(rs.getLong("bom_id")),
                rs.getObject("product_id") == null ? null
                        : String.valueOf(rs.getLong("product_id")),
                rs.getString("product_name"), rs.getBigDecimal("planned_quantity"),
                rs.getBigDecimal("completed_quantity"), rs.getString("status"),
                rs.getObject("planned_start", LocalDate.class),
                rs.getObject("planned_end", LocalDate.class), rs.getString("remark"),
                rs.getObject("created_at", LocalDateTime.class), materials);
    }

    private MapSqlParameterSource params(ManufacturingQuery query) {
        return new MapSqlParameterSource()
                .addValue("tenantId", TenantContext.tenantId())
                .addValue("limit", query.getSize())
                .addValue("offset", query.offset());
    }

    private void event(String aggregateType, long id, String eventType, Map<?, ?> payload) {
        outbox.append(aggregateType, String.valueOf(id), eventType,
                json.writeValueAsString(payload));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private record BomRecord(long id, Long productId, String productName, String status) {
    }

    private record BomItemRecord(long id, Long componentId, String componentName,
                                 BigDecimal quantity, BigDecimal lossRate,
                                 Long subBomId, int level) {
    }

    private record WorkOrderRecord(long id, long bomId, BigDecimal plannedQuantity,
                                   String status, String sourceBatchNo,
                                   String finishedBatchNo) {
    }

    private record MaterialRecord(long id, BigDecimal requiredQuantity,
                                  BigDecimal issuedQuantity) {
    }
}
