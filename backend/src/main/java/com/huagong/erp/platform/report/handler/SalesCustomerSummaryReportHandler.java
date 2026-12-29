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

/** Contract count and amount grouped by customer. */
@Component
public class SalesCustomerSummaryReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM sal_contract c
            LEFT JOIN crm_customer cu
              ON cu.id = c.customer_id AND cu.tenant_id = c.tenant_id
            """;

    private static final String GROUP_BY = " GROUP BY cu.id, cu.name ";

    private final JdbcTemplate jdbc;
    private final DataScopeService dataScopeService;

    public SalesCustomerSummaryReportHandler(JdbcTemplate jdbc, DataScopeService dataScopeService) {
        this.jdbc = jdbc;
        this.dataScopeService = dataScopeService;
    }

    @Override
    public String key() {
        return "SALES_CUSTOMER_SUMMARY";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("customerName", "客户"),
                new ReportDtos.ReportColumn("contractCount", "合同数"),
                new ReportDtos.ReportColumn("totalAmount", "合同金额"),
                new ReportDtos.ReportColumn("lastSignDate", "最近签约"));
    }

    @Override
    public ReportData query(Map<String, String> params, int page, int size) {
        List<Object> args = new ArrayList<>();
        String where = where(params, args);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT cu.id "
                + FROM + where + GROUP_BY + ") t", Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((page - 1) * size);
        List<List<Object>> rows = jdbc.query("SELECT COALESCE(cu.name, ''), COUNT(*),"
                        + " COALESCE(SUM(c.total_amount), 0), MAX(c.sign_date) "
                        + FROM + where + GROUP_BY
                        + " ORDER BY SUM(c.total_amount) DESC, cu.name LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        rs.getString(1),
                        rs.getLong(2),
                        rs.getBigDecimal(3),
                        nullSafe(rs.getObject(4, LocalDate.class))),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE c.tenant_id = ? AND c.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (cu.name LIKE ? OR cu.code LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
        }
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

    private static Object nullSafe(Object value) {
        return value == null ? "" : value;
    }
}
