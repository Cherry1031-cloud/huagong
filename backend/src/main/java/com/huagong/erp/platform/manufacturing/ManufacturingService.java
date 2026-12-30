package com.huagong.erp.platform.manufacturing;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Minimal production module in the monolith. Work-order completion also
 * writes the manual batch-link table used by inventory traceability.
 */
@Service
@RequiredArgsConstructor
public class ManufacturingService {

    private final JdbcTemplate jdbc;
    private final CompanyService companyService;
    private final com.huagong.erp.platform.inventory.stock.service.StockLedgerService stockLedgerService;
    private final com.huagong.erp.platform.inventory.batch.service.StockBatchService batchService;
    private final com.huagong.erp.platform.inventory.location.service.LocationStockService locationStockService;
    private final com.huagong.erp.platform.inventory.product.mapper.InvProductMapper productMapper;
    private final com.huagong.erp.platform.inventory.warehouse.mapper.InvWarehouseMapper warehouseMapper;

    public List<Map<String, Object>> boms(String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, code, product_id, product_name, version, status, remark, created_at
                  FROM mfg_bom WHERE tenant_id = ? AND deleted_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenant());
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (code LIKE ? OR product_name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> bom(long id) {
        Map<String, Object> bom = requireBom(id);
        bom.put("items", jdbc.queryForList("""
                SELECT id, component_id, sub_bom_id, component_name, quantity, loss_rate, remark
                  FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ? ORDER BY id
                """, tenant(), id));
        return bom;
    }

    @Transactional
    public long createBom(ManufacturingDtos.BomRequest request) {
        Long exists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mfg_bom WHERE tenant_id = ? AND code = ?
                """, Long.class, tenant(), request.code().trim());
        if (exists != null && exists > 0) {
            throw BizException.conflict("BOM 编号已存在");
        }
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO mfg_bom (id, tenant_id, company_id, code, product_id, product_name,
                    version, status, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)
                """, id, tenant(), company(), request.code().trim(), request.productId(),
                request.productName(), StringUtils.hasText(request.version())
                        ? request.version() : "V1", request.remark());
        insertItems(id, request.items());
        return id;
    }

    @Transactional
    public void updateBom(long id, ManufacturingDtos.BomRequest request) {
        requireBom(id);
        jdbc.update("""
                UPDATE mfg_bom SET code = ?, product_id = ?, product_name = ?, version = ?,
                    remark = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, request.code(), request.productId(), request.productName(),
                StringUtils.hasText(request.version()) ? request.version() : "V1",
                request.remark(), id, tenant());
        jdbc.update("DELETE FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ?", tenant(), id);
        insertItems(id, request.items());
    }

    @Transactional
    public void activateBom(long id) {
        requireBom(id);
        Long items = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ?
                """, Long.class, tenant(), id);
        if (items == null || items == 0) {
            throw BizException.badRequest("BOM 至少需要一个物料");
        }
        jdbc.update("UPDATE mfg_bom SET status = 'ACTIVE' WHERE id = ? AND tenant_id = ?",
                id, tenant());
    }

    public List<Map<String, Object>> explodedBom(long bomId, BigDecimal quantity) {
        BigDecimal factor = quantity == null || quantity.signum() <= 0 ? BigDecimal.ONE : quantity;
        List<Map<String, Object>> result = new ArrayList<>();
        explode(bomId, factor, 0, result);
        return result;
    }

    public List<Map<String, Object>> workOrders(String keyword, String status) {
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM mfg_work_order WHERE tenant_id = ? AND deleted_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenant());
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (code LIKE ? OR product_name LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (StringUtils.hasText(status)) {
            sql.append(" AND status = ?");
            args.add(status);
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    public Map<String, Object> workOrder(long id) {
        Map<String, Object> order = requireWorkOrder(id);
        order.put("materials", jdbc.queryForList("""
                SELECT id, component_id, component_name, required_quantity, issued_quantity
                  FROM mfg_work_order_material WHERE tenant_id = ? AND work_order_id = ?
                 ORDER BY id
                """, tenant(), id));
        order.put("outsourcing", jdbc.queryForList("""
                SELECT * FROM mfg_outsourcing WHERE tenant_id = ? AND work_order_id = ?
                 ORDER BY created_at
                """, tenant(), id));
        return order;
    }

    @Transactional
    public long createWorkOrder(ManufacturingDtos.WorkOrderRequest request) {
        if (request.plannedQuantity().signum() <= 0) {
            throw BizException.badRequest("计划数量必须大于 0");
        }
        Map<String, Object> bom = requireBom(request.bomId());
        if (!"ACTIVE".equals(bom.get("status"))) {
            throw BizException.conflict("只有已启用的 BOM 可以下达工单");
        }
        requireWarehouse(request.warehouseId(), company());
        long id = IdWorker.getId();
        int priority = request.priority() == null ? 5 : request.priority();
        if (priority < 1 || priority > 9) {
            throw BizException.badRequest("优先级必须在 1-9");
        }
        jdbc.update("""
                INSERT INTO mfg_work_order
                    (id, tenant_id, company_id, warehouse_id, code, bom_id, routing_id, product_id,
                     product_name, planned_quantity, completed_quantity, status, priority,
                     planned_start, planned_end, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'DRAFT', ?, ?, ?, ?)
                """, id, tenant(), company(), request.warehouseId(), "WO" + id, request.bomId(),
                request.routingId(), bom.get("product_id"), bom.get("product_name"),
                request.plannedQuantity(), priority, request.plannedStart(),
                request.plannedEnd(), request.remark());
        return id;
    }

    @Transactional
    public void release(long id) {
        Map<String, Object> order = requireWorkOrder(id);
        if (!"DRAFT".equals(order.get("status"))) {
            throw BizException.conflict("只有草稿工单可以下达");
        }
        BigDecimal planned = (BigDecimal) order.get("planned_quantity");
        List<Map<String, Object>> items = explodedBom(((Number) order.get("bom_id")).longValue(),
                planned);
        if (items.isEmpty()) {
            throw BizException.conflict("BOM 没有物料，无法下达工单");
        }
        jdbc.update("DELETE FROM mfg_work_order_material WHERE tenant_id = ? AND work_order_id = ?",
                tenant(), id);
        for (Map<String, Object> item : items) {
            jdbc.update("""
                    INSERT INTO mfg_work_order_material
                        (id, tenant_id, work_order_id, component_id, component_name,
                         required_quantity, issued_quantity)
                    VALUES (?, ?, ?, ?, ?, ?, 0)
                    """, IdWorker.getId(), tenant(), id, item.get("componentId"),
                    item.get("componentName"), item.get("quantity"));
        }
        transition(id, "DRAFT", "RELEASED");
    }

    @Transactional
    public void start(long id) {
        transition(id, "RELEASED", "IN_PROGRESS");
    }

    @Transactional
    public void issue(long id, ManufacturingDtos.IssueRequest request) {
        Map<String, Object> order = requireWorkOrder(id);
        String woStatus = String.valueOf(order.get("status"));
        if (!"RELEASED".equals(woStatus) && !"IN_PROGRESS".equals(woStatus)) {
            throw BizException.conflict("只有已下达或生产中的工单可以领料");
        }
        Long warehouseId = order.get("warehouse_id") == null ? null
                : ((Number) order.get("warehouse_id")).longValue();
        if (warehouseId == null) {
            throw BizException.conflict("工单未指定仓库，无法领料出库");
        }
        if (request.componentId() == null) {
            throw BizException.badRequest("请选择领料物料");
        }
        if (request.quantity().signum() <= 0) {
            throw BizException.badRequest("领料数量必须大于 0");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, required_quantity, issued_quantity FROM mfg_work_order_material
                 WHERE tenant_id = ? AND work_order_id = ? AND component_id = ?
                """, tenant(), id, request.componentId());
        if (rows.isEmpty()) {
            throw BizException.notFound("该工单没有此物料");
        }
        Map<String, Object> row = rows.get(0);
        BigDecimal required = (BigDecimal) row.get("required_quantity");
        BigDecimal issued = (BigDecimal) row.get("issued_quantity");
        if (issued.add(request.quantity()).compareTo(required) > 0) {
            throw BizException.conflict("领料数量超出需求数量");
        }
        jdbc.update("""
                INSERT INTO mfg_material_issue
                    (id, tenant_id, work_order_id, component_id, quantity, remark)
                VALUES (?, ?, ?, ?, ?, ?)
                """, IdWorker.getId(), tenant(), id, request.componentId(),
                request.quantity(), request.remark());
        jdbc.update("UPDATE mfg_work_order_material SET issued_quantity = ? WHERE id = ?",
                issued.add(request.quantity()), row.get("id"));
        batchService.assertOutboundAllowed(request.componentId(), warehouseId, request.quantity());
        batchService.consumeFefo(request.componentId(), warehouseId, request.quantity());
        stockLedgerService.decrease(request.componentId(), warehouseId, request.quantity(),
                BigDecimal.ZERO, "MFG_ISSUE", id, String.valueOf(order.get("code")));
        locationStockService.decreaseAcrossLocations(request.componentId(), warehouseId, request.quantity());
    }

    @Transactional
    public void complete(long id, ManufacturingDtos.CompleteRequest request) {
        Map<String, Object> order = requireWorkOrder(id);
        if (!"IN_PROGRESS".equals(order.get("status"))) {
            throw BizException.conflict("只有生产中的工单可以完工");
        }
        BigDecimal planned = (BigDecimal) order.get("planned_quantity");
        BigDecimal alreadyDone = order.get("completed_quantity") == null
                ? BigDecimal.ZERO : (BigDecimal) order.get("completed_quantity");
        BigDecimal newDone = alreadyDone.add(request.completedQuantity());
        if (request.completedQuantity().signum() <= 0 || newDone.compareTo(planned) > 0) {
            throw BizException.badRequest("完工数量必须大于 0 且累计完工不能超过计划数量");
        }
        String nextStatus = newDone.compareTo(planned) >= 0 ? "COMPLETED" : "IN_PROGRESS";
        String source = StringUtils.hasText(request.sourceBatchNo())
                ? request.sourceBatchNo() : (String) order.get("source_batch_no");
        String finished = StringUtils.hasText(request.finishedBatchNo())
                ? request.finishedBatchNo() : (String) order.get("finished_batch_no");
        jdbc.update("""
                UPDATE mfg_work_order SET status = ?, completed_quantity = ?,
                    source_batch_no = COALESCE(?, source_batch_no),
                    finished_batch_no = COALESCE(?, finished_batch_no), updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = 'IN_PROGRESS'
                """, nextStatus, newDone, source, finished, id, tenant());
        Long warehouseId = order.get("warehouse_id") == null ? null
                : ((Number) order.get("warehouse_id")).longValue();
        Long productId = order.get("product_id") == null ? null
                : ((Number) order.get("product_id")).longValue();
        if (productId != null && warehouseId != null) {
            BigDecimal totalCost = order.get("total_cost") == null ? BigDecimal.ZERO
                    : (BigDecimal) order.get("total_cost");
            BigDecimal unitCost = totalCost.signum() > 0
                    ? totalCost.divide(planned, 4, RoundingMode.HALF_UP)
                    : productCost(productId);
            if (StringUtils.hasText(finished)) {
                batchService.increase(productId, warehouseId, finished, null, null,
                        request.completedQuantity(), unitCost);
            }
            stockLedgerService.increase(productId, warehouseId, request.completedQuantity(),
                    BigDecimal.ZERO, unitCost, "MFG_COMPLETE", id,
                    String.valueOf(order.get("code")), finished, null);
            locationStockService.increaseAcrossLocations(productId, warehouseId, request.completedQuantity());
        }
        if (StringUtils.hasText(source) && StringUtils.hasText(finished)) {
            jdbc.update("""
                    INSERT INTO mfg_batch_link
                        (id, tenant_id, work_order_id, source_batch_no, finished_batch_no, quantity)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, IdWorker.getId(), tenant(), id, source, finished,
                    request.completedQuantity());
            if (productId != null) {
                jdbc.update("""
                        INSERT INTO inv_batch_link
                            (id, tenant_id, company_id, source_product_id, source_batch_no,
                             target_product_id, target_batch_no, quantity, remark)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, IdWorker.getId(), tenant(), order.get("company_id"),
                        productId, source, productId, finished,
                        request.completedQuantity(), "工单完工自动关联");
            }
        }
    }

    @Transactional
    public void cancel(long id) {
        int updated = jdbc.update("""
                UPDATE mfg_work_order SET status = 'CANCELLED', updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status IN ('DRAFT', 'RELEASED')
                  AND deleted_at IS NULL
                """, id, tenant());
        if (updated == 0) {
            throw BizException.conflict("工单状态不允许取消");
        }
    }

    @Transactional
    public void schedule(long id, ManufacturingDtos.ScheduleRequest request) {
        requireWorkOrder(id);
        int priority = request.priority() == null ? 5 : request.priority();
        jdbc.update("""
                UPDATE mfg_work_order SET planned_start = COALESCE(?, planned_start),
                    planned_end = COALESCE(?, planned_end), priority = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, request.plannedStart(), request.plannedEnd(), priority, id, tenant());
    }

    @Transactional
    public void recordCosts(long id, ManufacturingDtos.CostRequest request) {
        requireWorkOrder(id);
        BigDecimal material = nonNegative(request.materialCost());
        BigDecimal labor = nonNegative(request.laborCost());
        BigDecimal overhead = nonNegative(request.overheadCost());
        jdbc.update("""
                UPDATE mfg_work_order SET material_cost = ?, labor_cost = ?,
                    overhead_cost = ?, total_cost = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ?
                """, material, labor, overhead, material.add(labor).add(overhead), id, tenant());
    }

    @Transactional
    public long createOutsourcing(long id, ManufacturingDtos.OutsourcingRequest request) {
        requireWorkOrder(id);
        long outsourcingId = IdWorker.getId();
        jdbc.update("""
                INSERT INTO mfg_outsourcing
                    (id, tenant_id, work_order_id, operation, supplier_name, quantity, price, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, outsourcingId, tenant(), id, request.operation(), request.supplierName(),
                request.quantity(), request.price() == null ? BigDecimal.ZERO : request.price(),
                request.remark());
        return outsourcingId;
    }

    @Transactional
    public void setOutsourcingStatus(long id, String status) {
        if (!List.of("OPEN", "SENT", "RECEIVED", "CLOSED").contains(status)) {
            throw BizException.badRequest("委外状态不合法");
        }
        jdbc.update("UPDATE mfg_outsourcing SET status = ? WHERE id = ? AND tenant_id = ?",
                status, id, tenant());
    }

    public List<Map<String, Object>> routings() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM mfg_routing WHERE tenant_id = ? AND deleted_at IS NULL
                 ORDER BY created_at DESC
                """, tenant());
        for (Map<String, Object> row : rows) {
            row.put("steps", jdbc.queryForList("""
                    SELECT * FROM mfg_routing_step WHERE tenant_id = ? AND routing_id = ?
                     ORDER BY step_no
                    """, tenant(), row.get("id")));
        }
        return rows;
    }

    @Transactional
    public long createRouting(ManufacturingDtos.RoutingRequest request) {
        long id = IdWorker.getId();
        jdbc.update("""
                INSERT INTO mfg_routing (id, tenant_id, code, name, product_id, version, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenant(), request.code(), request.name(), request.productId(),
                StringUtils.hasText(request.version()) ? request.version() : "V1",
                request.remark());
        for (ManufacturingDtos.RoutingStepRequest step : request.steps()) {
            jdbc.update("""
                    INSERT INTO mfg_routing_step
                        (id, tenant_id, routing_id, step_no, name, work_center,
                         setup_minutes, run_minutes_unit)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, IdWorker.getId(), tenant(), id, step.stepNo(), step.name(),
                    step.workCenter(), nonNegative(step.setupMinutes()),
                    nonNegative(step.runMinutesUnit()));
        }
        return id;
    }

    private void insertItems(long bomId, List<ManufacturingDtos.BomItemRequest> items) {
        for (ManufacturingDtos.BomItemRequest item : items) {
            if (item.quantity() == null || item.quantity().signum() <= 0) {
                throw BizException.badRequest("BOM 物料数量必须大于 0");
            }
            jdbc.update("""
                    INSERT INTO mfg_bom_item
                        (id, tenant_id, bom_id, component_id, sub_bom_id, component_name,
                         quantity, loss_rate, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, IdWorker.getId(), tenant(), bomId, item.componentId(), item.subBomId(),
                    item.componentName(), item.quantity(), nonNegative(item.lossRate()),
                    item.remark());
        }
    }

    private void explode(long bomId, BigDecimal factor, int level,
                         List<Map<String, Object>> result) {
        if (level > 5) {
            throw BizException.badRequest("BOM 层级超过 5 层");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM mfg_bom_item WHERE tenant_id = ? AND bom_id = ? ORDER BY id
                """, tenant(), bomId);
        for (Map<String, Object> row : rows) {
            BigDecimal loss = row.get("loss_rate") == null ? BigDecimal.ZERO
                    : (BigDecimal) row.get("loss_rate");
            BigDecimal qty = ((BigDecimal) row.get("quantity"))
                    .multiply(BigDecimal.ONE.add(loss)).multiply(factor)
                    .setScale(4, RoundingMode.HALF_UP);
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("componentId", row.get("component_id"));
            item.put("componentName", row.get("component_name"));
            item.put("quantity", qty);
            item.put("level", level);
            result.add(item);
            if (row.get("sub_bom_id") != null) {
                explode(((Number) row.get("sub_bom_id")).longValue(), qty, level + 1, result);
            }
        }
    }

    private void transition(long id, String from, String to) {
        int updated = jdbc.update("""
                UPDATE mfg_work_order SET status = ?, updated_at = NOW(3)
                WHERE id = ? AND tenant_id = ? AND status = ? AND deleted_at IS NULL
                """, to, id, tenant(), from);
        if (updated == 0) {
            throw BizException.conflict("工单状态不允许该操作");
        }
    }

    private Map<String, Object> requireBom(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM mfg_bom WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, tenant());
        if (rows.isEmpty()) {
            throw BizException.notFound("BOM 不存在");
        }
        return new java.util.LinkedHashMap<>(rows.get(0));
    }

    private Map<String, Object> requireWorkOrder(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM mfg_work_order WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, id, tenant());
        if (rows.isEmpty()) {
            throw BizException.notFound("生产工单不存在");
        }
        return new java.util.LinkedHashMap<>(rows.get(0));
    }

    private long tenant() {
        return TenantContext.getOrDefault();
    }

    private Long company() {
        Long context = CompanyContext.get();
        return context == null ? companyService.resolveForCreate() : context;
    }

    private void requireWarehouse(Long warehouseId, Long companyId) {
        if (warehouseId == null) {
            throw BizException.badRequest("请选择生产仓库");
        }
        var warehouse = warehouseMapper.selectById(warehouseId);
        if (warehouse == null) {
            throw BizException.badRequest("仓库不存在");
        }
        if (warehouse.getCompanyId() != null && companyId != null
                && !warehouse.getCompanyId().equals(companyId)) {
            throw BizException.badRequest("仓库不属于当前公司");
        }
    }

    private BigDecimal productCost(Long productId) {
        var product = productMapper.selectById(productId);
        return product == null || product.getPurchasePrice() == null
                ? BigDecimal.ZERO : product.getPurchasePrice();
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        if (amount.signum() < 0) {
            throw BizException.badRequest("数值不能为负");
        }
        return amount.setScale(4, RoundingMode.HALF_UP);
    }
}
