package com.huagong.erp.platform.finance.invoice.service;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconRow;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconSummary;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconView;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 合同维度的开票与应收对账：合同金额、累计开票、累计收款与差额。
 * 所有金额统一折算为本位币比较。
 */
@Service
@RequiredArgsConstructor
public class InvoiceReconciliationService {

    public static final String OVER_INVOICED = "OVER_INVOICED";
    public static final String UNINVOICED = "UNINVOICED";
    public static final String PARTIAL = "PARTIAL";
    public static final String INVOICED = "INVOICED";

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    private final JdbcTemplate jdbc;

    public InvoiceReconView reconciliation(String keyword) {
        return reconciliation(keyword, null, null);
    }

    public InvoiceReconView reconciliation(String keyword, java.time.LocalDate from, java.time.LocalDate to) {
        long tenant = TenantContext.getOrDefault();
        boolean period = from != null || to != null;
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT c.id AS contract_id, c.code AS contract_code, c.title AS contract_title,
                       cu.name AS customer_name,
                       COALESCE(c.base_total_amount, c.total_amount * COALESCE(c.exchange_rate, 1), 0)
                           AS contract_base,
                       COALESCE(c.exchange_rate, 1) AS exchange_rate,
                       COALESCE(inv.invoiced_base, 0) AS invoiced_base,
                       COALESCE(inv.invoice_count, 0) AS invoice_count,
                       COALESCE(ar.received_amount, 0) AS received_amount
                FROM sal_contract c
                LEFT JOIN crm_customer cu ON cu.id = c.customer_id
                LEFT JOIN (
                    SELECT contract_id, SUM(base_total_amount) AS invoiced_base, COUNT(*) AS invoice_count
                    FROM fin_invoice
                    WHERE tenant_id = ? AND direction = 'SALES' AND status = 'NORMAL'
                      AND contract_id IS NOT NULL AND deleted_at IS NULL
                """);
        params.add(tenant);
        if (from != null) {
            sql.append(" AND invoice_date >= ?");
            params.add(from);
        }
        if (to != null) {
            sql.append(" AND invoice_date <= ?");
            params.add(to);
        }
        sql.append("""
                    GROUP BY contract_id
                ) inv ON inv.contract_id = c.id
                LEFT JOIN (
                """);
        if (period) {
            sql.append("""
                    SELECT r.contract_id, SUM(r.amount) AS received_amount
                    FROM sal_receipt_record r
                    WHERE r.tenant_id = ? AND r.deleted_at IS NULL
                    """);
            params.add(tenant);
            if (from != null) {
                sql.append(" AND r.receive_date >= ?");
                params.add(from);
            }
            if (to != null) {
                sql.append(" AND r.receive_date <= ?");
                params.add(to);
            }
            sql.append(" GROUP BY r.contract_id");
        } else {
            sql.append("""
                    SELECT contract_id, SUM(received_amount) AS received_amount
                    FROM sal_payment_plan
                    WHERE tenant_id = ? AND contract_id IS NOT NULL AND deleted_at IS NULL
                    GROUP BY contract_id
                    """);
            params.add(tenant);
        }
        sql.append("""
                ) ar ON ar.contract_id = c.id
                WHERE c.tenant_id = ? AND c.deleted_at IS NULL AND c.status <> 'DRAFT'
                """);
        params.add(tenant);
        if (StringUtils.hasText(keyword)) {
            sql.append(" AND (c.code LIKE ? OR c.title LIKE ? OR cu.name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY c.id DESC");

        List<Map<String, Object>> records = jdbc.queryForList(sql.toString(), params.toArray());

        List<InvoiceReconRow> rows = new ArrayList<>(records.size());
        BigDecimal totalContract = ZERO;
        BigDecimal totalInvoiced = ZERO;
        BigDecimal totalReceived = ZERO;
        BigDecimal totalUninvoiced = ZERO;
        BigDecimal totalOutstanding = ZERO;

        for (Map<String, Object> record : records) {
            BigDecimal contractAmount = scale(decimal(record.get("contract_base")));
            BigDecimal invoiced = scale(decimal(record.get("invoiced_base")));
            BigDecimal exchangeRate = decimal(record.get("exchange_rate"));
            if (exchangeRate.signum() == 0) {
                exchangeRate = ONE;
            }
            BigDecimal received = scale(decimal(record.get("received_amount")).multiply(exchangeRate));
            BigDecimal uninvoiced = contractAmount.subtract(invoiced);
            BigDecimal outstanding = contractAmount.subtract(received);
            BigDecimal invoiceOutstanding = invoiced.subtract(received);
            int invoiceCount = number(record.get("invoice_count")).intValue();

            totalContract = totalContract.add(contractAmount);
            totalInvoiced = totalInvoiced.add(invoiced);
            totalReceived = totalReceived.add(received);
            totalUninvoiced = totalUninvoiced.add(uninvoiced);
            totalOutstanding = totalOutstanding.add(outstanding);

            rows.add(new InvoiceReconRow(
                    longNumber(record.get("contract_id")),
                    string(record.get("contract_code")),
                    string(record.get("contract_title")),
                    string(record.get("customer_name")),
                    contractAmount, invoiced, uninvoiced, received, outstanding, invoiceOutstanding,
                    invoiceCount, status(contractAmount, invoiced)));
        }

        StringBuilder unlinkedSql = new StringBuilder("""
                SELECT COUNT(*) AS cnt, COALESCE(SUM(base_total_amount), 0) AS amount
                FROM fin_invoice
                WHERE tenant_id = ? AND direction = 'SALES' AND status = 'NORMAL'
                  AND contract_id IS NULL AND deleted_at IS NULL
                """);
        List<Object> unlinkedParams = new ArrayList<>(List.of(tenant));
        if (from != null) {
            unlinkedSql.append(" AND invoice_date >= ?");
            unlinkedParams.add(from);
        }
        if (to != null) {
            unlinkedSql.append(" AND invoice_date <= ?");
            unlinkedParams.add(to);
        }
        if (StringUtils.hasText(keyword)) {
            unlinkedSql.append(" AND (partner_name LIKE ? OR invoice_no LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            unlinkedParams.add(like);
            unlinkedParams.add(like);
        }
        Map<String, Object> unlinked = jdbc.queryForMap(unlinkedSql.toString(), unlinkedParams.toArray());

        InvoiceReconSummary summary = new InvoiceReconSummary(
                rows.size(), scale(totalContract), scale(totalInvoiced), scale(totalReceived),
                scale(totalUninvoiced), scale(totalOutstanding),
                number(unlinked.get("cnt")).intValue(), scale(decimal(unlinked.get("amount"))));
        return new InvoiceReconView(rows, summary);
    }

    public List<com.huagong.erp.platform.finance.invoice.dto.InvoiceReconExportRow> exportRows(
            String keyword, java.time.LocalDate from, java.time.LocalDate to) {
        return reconciliation(keyword, from, to).rows().stream().map(row -> {
            com.huagong.erp.platform.finance.invoice.dto.InvoiceReconExportRow export =
                    new com.huagong.erp.platform.finance.invoice.dto.InvoiceReconExportRow();
            export.setContractCode(row.contractCode());
            export.setContractTitle(row.contractTitle());
            export.setCustomerName(row.customerName());
            export.setContractAmount(row.contractAmount());
            export.setInvoicedAmount(row.invoicedAmount());
            export.setUninvoicedAmount(row.uninvoicedAmount());
            export.setReceivedAmount(row.receivedAmount());
            export.setOutstandingAmount(row.outstandingAmount());
            export.setInvoiceOutstandingAmount(row.invoiceOutstandingAmount());
            export.setInvoiceCount(row.invoiceCount());
            export.setStatusText(statusLabel(row.status()));
            return export;
        }).toList();
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case OVER_INVOICED -> "超额开票";
            case UNINVOICED -> "未开票";
            case PARTIAL -> "部分开票";
            case INVOICED -> "已开票";
            default -> status;
        };
    }

    private static String status(BigDecimal contractAmount, BigDecimal invoiced) {
        if (invoiced.compareTo(contractAmount.add(TOLERANCE)) > 0) {
            return OVER_INVOICED;
        }
        if (invoiced.compareTo(ZERO) == 0) {
            return UNINVOICED;
        }
        if (invoiced.compareTo(contractAmount.subtract(TOLERANCE)) < 0) {
            return PARTIAL;
        }
        return INVOICED;
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        return ZERO;
    }

    private static Number number(Object value) {
        return value instanceof Number number ? number : 0;
    }

    private static Long longNumber(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }
}
