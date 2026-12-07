package com.huagong.erp.platform.report.handler;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.report.dto.ReportDtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class InventoryStockReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM inv_inventory i
            JOIN inv_product p ON p.id = i.product_id AND p.tenant_id = i.tenant_id
            JOIN inv_warehouse w ON w.id = i.warehouse_id AND w.tenant_id = i.tenant_id
            """;

    private final JdbcTemplate jdbc;

    public InventoryStockReportHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String key() {
        return "INVENTORY_STOCK_LIST";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("productCode", "产品编码"),
                new ReportDtos.ReportColumn("productName", "产品"),
                new ReportDtos.ReportColumn("warehouseName", "仓库"),
                new ReportDtos.ReportColumn("quantity", "库存数量"),
                new ReportDtos.ReportColumn("updatedAt", "更新时间"));
    }

    @Override
    public ReportData query(Map<String, String> params, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(params, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + FROM + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = jdbc.query(
                "SELECT p.code AS product_code, p.name AS product_name,"
                        + " w.name AS warehouse_name, i.quantity, i.updated_at " + FROM + where
                        + " ORDER BY p.code, w.name LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        nullSafe(rs.getString("product_code")),
                        nullSafe(rs.getString("product_name")),
                        nullSafe(rs.getString("warehouse_name")),
                        nullSafe(rs.getBigDecimal("quantity")),
                        nullSafe(rs.getObject("updated_at", java.time.LocalDateTime.class))),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE i.tenant_id = ? AND i.deleted_at IS NULL"
                        + " AND p.deleted_at IS NULL AND w.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (p.code LIKE ? OR p.name LIKE ? OR w.name LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
            args.add(keyword);
        }
        return where.toString();
    }

    private static Object nullSafe(Object value) {
        return value == null ? "" : value;
    }
}
