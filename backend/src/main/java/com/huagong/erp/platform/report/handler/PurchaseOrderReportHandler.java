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

@Component
public class PurchaseOrderReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM pur_order o
            LEFT JOIN pur_supplier s
              ON s.id = o.supplier_id AND s.tenant_id = o.tenant_id
            """;

    private final JdbcTemplate jdbc;

    public PurchaseOrderReportHandler(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String key() {
        return "PURCHASE_ORDER_LIST";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("code", "采购单号"),
                new ReportDtos.ReportColumn("supplierName", "供应商"),
                new ReportDtos.ReportColumn("orderDate", "下单日期"),
                new ReportDtos.ReportColumn("status", "状态"),
                new ReportDtos.ReportColumn("totalQuantity", "数量"),
                new ReportDtos.ReportColumn("totalAmount", "金额"),
                new ReportDtos.ReportColumn("createdAt", "创建时间"));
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
        List<List<Object>> rows = jdbc.query("SELECT o.code, s.name, o.order_date, o.status,"
                        + " o.total_quantity, o.total_amount, o.created_at " + FROM + where
                        + " ORDER BY o.created_at DESC, o.id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        nullSafe(rs.getString("code")),
                        nullSafe(rs.getString("name")),
                        nullSafe(rs.getObject("order_date", LocalDate.class)),
                        nullSafe(rs.getString("status")),
                        nullSafe(rs.getBigDecimal("total_quantity")),
                        nullSafe(rs.getBigDecimal("total_amount")),
                        nullSafe(rs.getObject("created_at", java.time.LocalDateTime.class))),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE o.tenant_id = ? AND o.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (o.code LIKE ? OR s.name LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
        }
        if (StringUtils.hasText(params.get("status"))) {
            where.append(" AND o.status = ?");
            args.add(params.get("status").trim());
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
