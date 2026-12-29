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

@Component
public class SalesContractReportHandler implements ReportHandler {

    private static final String FROM = """
            FROM sal_contract c
            LEFT JOIN crm_customer cu
              ON cu.id = c.customer_id AND cu.tenant_id = c.tenant_id
            """;

    private final JdbcTemplate jdbc;
    private final DataScopeService dataScopeService;

    public SalesContractReportHandler(JdbcTemplate jdbc, DataScopeService dataScopeService) {
        this.jdbc = jdbc;
        this.dataScopeService = dataScopeService;
    }

    @Override
    public String key() {
        return "SALES_CONTRACT_LIST";
    }

    @Override
    public List<ReportDtos.ReportColumn> columns() {
        return List.of(
                new ReportDtos.ReportColumn("code", "合同编号"),
                new ReportDtos.ReportColumn("title", "合同标题"),
                new ReportDtos.ReportColumn("customerName", "客户"),
                new ReportDtos.ReportColumn("status", "状态"),
                new ReportDtos.ReportColumn("signDate", "签约日期"),
                new ReportDtos.ReportColumn("totalAmount", "合同金额"),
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
        List<List<Object>> rows = jdbc.query("SELECT c.code, c.title, cu.name, c.status,"
                        + " c.sign_date, c.total_amount, c.created_at " + FROM + where
                        + " ORDER BY c.created_at DESC, c.id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> List.of(
                        nullSafe(rs.getString("code")),
                        nullSafe(rs.getString("title")),
                        nullSafe(rs.getString("name")),
                        nullSafe(rs.getString("status")),
                        nullSafe(rs.getObject("sign_date", LocalDate.class)),
                        nullSafe(rs.getBigDecimal("total_amount")),
                        nullSafe(rs.getObject("created_at", java.time.LocalDateTime.class))),
                pageArgs.toArray());
        return new ReportData(rows, total == null ? 0 : total);
    }

    private String where(Map<String, String> params, List<Object> args) {
        StringBuilder where = new StringBuilder(
                " WHERE c.tenant_id = ? AND c.deleted_at IS NULL");
        args.add(TenantContext.getOrDefault());
        if (StringUtils.hasText(params.get("keyword"))) {
            where.append(" AND (c.code LIKE ? OR c.title LIKE ? OR cu.name LIKE ?)");
            String keyword = "%" + params.get("keyword").trim() + "%";
            args.add(keyword);
            args.add(keyword);
            args.add(keyword);
        }
        if (StringUtils.hasText(params.get("status"))) {
            where.append(" AND c.status = ?");
            args.add(params.get("status").trim());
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
