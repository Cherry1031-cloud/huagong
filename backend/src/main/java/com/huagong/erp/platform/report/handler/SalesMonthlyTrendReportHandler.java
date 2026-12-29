package com.huagong.erp.platform.report.handler;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.security.DataScopeService;
import com.huagong.erp.platform.report.dto.ReportDtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Monthly signed-contract count and amount. */
@Component
public class SalesMonthlyTrendReportHandler implements ReportHandler {

    private static final String FROM = " FROM sal_contract c ";

    private static final String GROUP_BY = " GROUP BY DATE_FORMAT(c.sign_date, '%Y-%m') ";

    private final JdbcTemplate jdbc;
    private final DataScopeService dataScopeService;

    public SalesMonthlyTrendReportHandler(JdbcTemplate jdbc, DataScopeService dataScopeService) {
        this.jdbc = jdbc;
        this.dataScopeService = dataScopeService;
    }

    @Override
    public String key() {
        return "SALES_MONTHLY_TREND";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("month", "月份"),
                new ReportDtos.ReportColumn("contractCount", "合同数"),
                new ReportDtos.ReportColumn("customerCount", "客户数"),
                new ReportDtos.ReportColumn("totalAmount", "合同金额"));
    }

    @Override
    public ReportData query(Map<String, String> params, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(params, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT "
                + "DATE_FORMAT(c.sign_date, '%Y-%m') " + FROM + where + GROUP_BY + ") t",
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = jdbc.query("SELECT DATE_FORMAT(c.sign_date, '%Y-%m'),"
                        + " COUNT(*), COUNT(DISTINCT c.customer_id),"
                        + " COALESCE(SUM(c.total_amount), 0) "
                        + FROM + where + GROUP_BY
                        + " ORDER BY DATE_FORMAT(c.sign_date, '%Y-%m') LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        rs.getString(1),
                        rs.getLong(2),
                        rs.getLong(3),
                        rs.getBigDecimal(4)),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE c.tenant_id = ? AND c.deleted_at IS NULL AND c.sign_date IS NOT NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("startDate"))) {
            where.append(" AND c.sign_date >= ?");
            args.add(LocalDate.parse(params.get("startDate").trim()));
        }
        if (StringUtils.hasText(params.get("endDate"))) {
            where.append(" AND c.sign_date <= ?");
            args.add(LocalDate.parse(params.get("endDate").trim()));
        }
        String scope = dataScopeService.conditionSql("c.dept_id", "c.owner_id");
        if (scope != null) {
            where.append(" AND (").append(scope).append(")");
        }
        return where.toString();
    }
}
