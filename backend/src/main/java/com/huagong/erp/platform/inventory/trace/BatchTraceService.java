package com.huagong.erp.platform.inventory.trace;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.company.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BatchTraceService {

    private final JdbcTemplate jdbc;
    private final CompanyService companyService;

    public TraceView trace(String batchNo, Long productId, Long warehouseId) {
        if (!StringUtils.hasText(batchNo)) {
            throw BizException.badRequest("批号不能为空");
        }
        long tenant = TenantContext.getOrDefault();
        Set<Long> companies = visibleCompanies();
        String companySql = "";
        List<Object> companyArgs = new ArrayList<>();
        if (companies != null) {
            if (companies.isEmpty()) {
                return new TraceView(List.of(), List.of(), List.of());
            }
            companySql = " AND w.company_id IN (" + String.join(",",
                    companies.stream().map(id -> "?").toList()) + ")";
            companyArgs.addAll(companies);
        }

        List<Object> args = new ArrayList<>();
        args.add(tenant);
        args.add(batchNo.trim());
        args.addAll(companyArgs);
        StringBuilder where = new StringBuilder(
                " WHERE b.tenant_id = ? AND b.batch_no = ? AND b.deleted_at IS NULL");
        where.append(companySql);
        if (productId != null) {
            where.append(" AND b.product_id = ?");
            args.add(productId);
        }
        if (warehouseId != null) {
            where.append(" AND b.warehouse_id = ?");
            args.add(warehouseId);
        }
        List<BatchRow> batches = jdbc.query("""
                SELECT b.product_id, p.code AS product_code, p.name AS product_name,
                       b.warehouse_id, w.code AS warehouse_code, w.name AS warehouse_name,
                       b.batch_no, b.production_date, b.expiry_date, b.quantity
                FROM inv_stock_batch b
                JOIN inv_product p ON p.id = b.product_id AND p.tenant_id = b.tenant_id
                JOIN inv_warehouse w ON w.id = b.warehouse_id AND w.tenant_id = b.tenant_id
                """ + where + " ORDER BY w.code, p.code", (rs, rowNum) -> new BatchRow(
                rs.getLong("product_id"), rs.getString("product_code"), rs.getString("product_name"),
                rs.getLong("warehouse_id"), rs.getString("warehouse_code"),
                rs.getString("warehouse_name"), rs.getString("batch_no"),
                rs.getObject("production_date", LocalDate.class),
                rs.getObject("expiry_date", LocalDate.class),
                rs.getBigDecimal("quantity")), args.toArray());
        if (batches.isEmpty()) {
            throw BizException.notFound("未找到该批号");
        }

        List<Object> eventArgs = new ArrayList<>();
        eventArgs.add(tenant);
        eventArgs.add(batchNo.trim());
        eventArgs.addAll(companyArgs);
        StringBuilder eventWhere = new StringBuilder(
                " WHERE t.tenant_id = ? AND t.batch_no = ?");
        eventWhere.append(companySql);
        if (productId != null) {
            eventWhere.append(" AND t.product_id = ?");
            eventArgs.add(productId);
        }
        if (warehouseId != null) {
            eventWhere.append(" AND t.warehouse_id = ?");
            eventArgs.add(warehouseId);
        }
        List<EventRow> events = jdbc.query("""
                SELECT t.direction, t.quantity, t.biz_type, t.biz_id, t.biz_no,
                       t.occurred_at, w.name AS warehouse_name
                FROM inv_inventory_transaction t
                JOIN inv_warehouse w ON w.id = t.warehouse_id AND w.tenant_id = t.tenant_id
                """ + eventWhere + " ORDER BY t.occurred_at, t.id",
                (rs, rowNum) -> new EventRow(rs.getString("direction"),
                        rs.getBigDecimal("quantity"), rs.getString("biz_type"),
                        rs.getObject("biz_id", Long.class), rs.getString("biz_no"),
                        rs.getObject("occurred_at", LocalDateTime.class),
                        rs.getString("warehouse_name"), null), eventArgs.toArray());
        for (int i = 0; i < events.size(); i++) {
            events.set(i, events.get(i).withParty(party(tenant,
                    events.get(i).bizType(), events.get(i).bizId())));
        }
        List<LinkRow> links = links(tenant, batchNo.trim(), productId, companies);
        return new TraceView(batches, events, links);
    }

    private List<LinkRow> links(long tenant, String batchNo, Long productId, Set<Long> companies) {
        StringBuilder sql = new StringBuilder("""
                SELECT sp.code AS source_code, sp.name AS source_name,
                       l.source_batch_no, tp.code AS target_code, tp.name AS target_name,
                       l.target_batch_no, l.quantity, l.remark
                FROM inv_batch_link l
                JOIN inv_product sp ON sp.id = l.source_product_id AND sp.tenant_id = l.tenant_id
                JOIN inv_product tp ON tp.id = l.target_product_id AND tp.tenant_id = l.tenant_id
                WHERE l.tenant_id = ? AND l.deleted_at IS NULL
                  AND ((l.source_batch_no = ?) OR (l.target_batch_no = ?))
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenant);
        args.add(batchNo);
        args.add(batchNo);
        if (productId != null) {
            sql.append(" AND (l.source_product_id = ? OR l.target_product_id = ?)");
            args.add(productId);
            args.add(productId);
        }
        if (companies != null) {
            if (companies.isEmpty()) {
                return List.of();
            }
            sql.append(" AND l.company_id IN (")
                    .append(String.join(",", companies.stream().map(id -> "?").toList()))
                    .append(")");
            args.addAll(companies);
        }
        sql.append(" ORDER BY l.created_at, l.id");
        return jdbc.query(sql.toString(), (rs, rowNum) -> new LinkRow(
                rs.getString("source_code"), rs.getString("source_name"),
                rs.getString("source_batch_no"), rs.getString("target_code"),
                rs.getString("target_name"), rs.getString("target_batch_no"),
                rs.getBigDecimal("quantity"), rs.getString("remark")), args.toArray());
    }

    @org.springframework.transaction.annotation.Transactional
    public void link(BatchLinkRequest request) {
        long tenant = TenantContext.getOrDefault();
        Long source = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_product WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Long.class, request.sourceProductId(), tenant);
        Long target = jdbc.queryForObject("""
                SELECT COUNT(*) FROM inv_product WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, Long.class, request.targetProductId(), tenant);
        if (source == null || source == 0 || target == null || target == 0) {
            throw BizException.badRequest("产品不存在");
        }
        String sourceBatch = request.sourceBatchNo().trim();
        String targetBatch = request.targetBatchNo().trim();
        if (request.sourceProductId().equals(request.targetProductId())
                && sourceBatch.equals(targetBatch)) {
            throw BizException.badRequest("源批次与成品批次不能相同");
        }
        jdbc.update("""
                INSERT INTO inv_batch_link
                    (id, tenant_id, company_id, source_product_id, source_batch_no,
                     target_product_id, target_batch_no, quantity, remark)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), tenant,
                CompanyContext.get(), request.sourceProductId(), sourceBatch,
                request.targetProductId(), targetBatch, request.quantity(), request.remark());
    }

    private String party(long tenant, String bizType, Long bizId) {
        if (bizId == null || bizType == null) {
            return null;
        }
        try {
            return switch (bizType) {
                case "SALES_DELIVERY" -> jdbc.queryForObject("""
                        SELECT cu.name FROM sal_delivery d
                        JOIN sal_contract c ON c.id = d.contract_id AND c.tenant_id = d.tenant_id
                        LEFT JOIN crm_customer cu ON cu.id = c.customer_id AND cu.tenant_id = c.tenant_id
                        WHERE d.id = ? AND d.tenant_id = ?
                        """, String.class, bizId, tenant);
                case "STOCK_OUT" -> jdbc.queryForObject("""
                        SELECT cu.name FROM inv_stock_out s
                        LEFT JOIN crm_customer cu ON cu.id = s.customer_id AND cu.tenant_id = s.tenant_id
                        WHERE s.id = ? AND s.tenant_id = ?
                        """, String.class, bizId, tenant);
                case "PURCHASE_RETURN" -> jdbc.queryForObject("""
                        SELECT s.name FROM pur_return r
                        JOIN pur_supplier s ON s.id = r.supplier_id AND s.tenant_id = r.tenant_id
                        WHERE r.id = ? AND r.tenant_id = ?
                        """, String.class, bizId, tenant);
                case "SALES_RETURN" -> jdbc.queryForObject("""
                        SELECT cu.name FROM sal_return r
                        JOIN sal_contract c ON c.id = r.contract_id AND c.tenant_id = r.tenant_id
                        LEFT JOIN crm_customer cu ON cu.id = c.customer_id AND cu.tenant_id = c.tenant_id
                        WHERE r.id = ? AND r.tenant_id = ?
                        """, String.class, bizId, tenant);
                default -> null;
            };
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private Set<Long> visibleCompanies() {
        if (CompanyContext.get() != null) {
            return Set.of(CompanyContext.get());
        }
        return companyService.seesAllCompanies() ? null : companyService.accessibleCompanyIds();
    }

    public record BatchRow(Long productId, String productCode, String productName,
                           Long warehouseId, String warehouseCode, String warehouseName,
                           String batchNo, LocalDate productionDate, LocalDate expiryDate,
                           BigDecimal quantity) {
    }

    public record EventRow(String direction, BigDecimal quantity, String bizType, Long bizId,
                           String bizNo, LocalDateTime occurredAt, String warehouseName,
                           String party) {
        EventRow withParty(String value) {
            return new EventRow(direction, quantity, bizType, bizId, bizNo, occurredAt,
                    warehouseName, value);
        }
    }

    public record LinkRow(String sourceProductCode, String sourceProductName,
                          String sourceBatchNo, String targetProductCode,
                          String targetProductName, String targetBatchNo,
                          BigDecimal quantity, String remark) {
    }

    public record TraceView(List<BatchRow> batches, List<EventRow> events, List<LinkRow> links) {
    }
}
