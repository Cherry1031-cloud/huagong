package com.huagong.erp.platform.report.handler;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.report.dto.ReportDtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Product count, quantity and purchase-cost value grouped by warehouse. */
@Component
public class InventoryWarehouseSummaryReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM inv_inventory i
            JOIN inv_product p ON p.id = i.product_id AND p.tenant_id = i.tenant_id
            JOIN inv_warehouse w ON w.id = i.warehouse_id AND w.tenant_id = i.tenant_id
            """;

    private static final String GROUP_BY = " GROUP BY w.id, w.code, w.name ";

    private final JdbcTemplate jdbc;

    public InventoryWarehouseSummaryReportHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String key() {
        return "INVENTORY_WAREHOUSE_SUMMARY";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("warehouseCode", "仓库编码"),
                new ReportDtos.ReportColumn("warehouseName", "仓库"),
                new ReportDtos.ReportColumn("productCount", "产品数"),
                new ReportDtos.ReportColumn("totalQuantity", "库存数量"),
                new ReportDtos.ReportColumn("stockValue", "库存成本"));
    }

    @Override
    public ReportData query(Map<String, String> params, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(params, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT w.id "
                + FROM + where + GROUP_BY + ") t", Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = jdbc.query("SELECT w.code, COALESCE(w.name, ''),"
                        + " COUNT(DISTINCT i.product_id), COALESCE(SUM(i.quantity), 0),"
                        + " COALESCE(SUM(i.quantity * p.purchase_price), 0) "
                        + FROM + where + GROUP_BY
                        + " ORDER BY SUM(i.quantity * p.purchase_price) DESC, w.code"
                        + " LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getLong(3),
                        rs.getBigDecimal(4),
                        rs.getBigDecimal(5)),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE i.tenant_id = ? AND i.deleted_at IS NULL"
                        + " AND p.deleted_at IS NULL AND w.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (w.code LIKE ? OR w.name LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
        }
        return where.toString();
    }
}
