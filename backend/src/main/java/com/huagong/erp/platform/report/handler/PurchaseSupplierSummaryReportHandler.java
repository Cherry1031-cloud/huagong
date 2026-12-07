package com.huagong.erp.platform.report.handler;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.report.dto.ReportDtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Purchase order count and amount grouped by supplier. */
@Component
public class PurchaseSupplierSummaryReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM pur_order o
            LEFT JOIN pur_supplier s
              ON s.id = o.supplier_id AND s.tenant_id = o.tenant_id
            """;

    private static final String GROUP_BY = " GROUP BY s.id, s.name ";

    private final JdbcTemplate jdbc;

    public PurchaseSupplierSummaryReportHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String key() {
        return "PURCHASE_SUPPLIER_SUMMARY";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("supplierName", "供应商"),
                new ReportDtos.ReportColumn("orderCount", "采购单数"),
                new ReportDtos.ReportColumn("totalQuantity", "采购数量"),
                new ReportDtos.ReportColumn("totalAmount", "采购金额"),
                new ReportDtos.ReportColumn("lastOrderDate", "最近下单"));
    }

    @Override
    public ReportData query(Map<String, String> params, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(params, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT s.id "
                + FROM + where + GROUP_BY + ") t", Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = jdbc.query("SELECT COALESCE(s.name, ''), COUNT(*),"
                        + " COALESCE(SUM(o.total_quantity), 0), COALESCE(SUM(o.total_amount), 0),"
                        + " MAX(o.order_date) "
                        + FROM + where + GROUP_BY
                        + " ORDER BY SUM(o.total_amount) DESC, s.name LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        rs.getString(1),
                        rs.getLong(2),
                        rs.getBigDecimal(3),
                        rs.getBigDecimal(4),
                        nullSafe(rs.getObject(5, LocalDate.class))),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE o.tenant_id = ? AND o.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (s.name LIKE ? OR s.code LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
        }
        if (StringUtils.hasText(params.get("startDate"))) {
            where.append(" AND o.order_date >= ?");
            args.add(LocalDate.parse(params.get("startDate").trim()));
        }
        if (StringUtils.hasText(params.get("endDate"))) {
            where.append(" AND o.order_date <= ?");
            args.add(LocalDate.parse(params.get("endDate").trim()));
        }
        return where.toString();
    }

    private static Object nullSafe(Object value) {
        return value == null ? "" : value;
    }
}
