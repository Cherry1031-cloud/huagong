package com.huagong.erp.platform.finance.ledger.service;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.company.CompanyContext;
import com.huagong.erp.platform.finance.ledger.dto.ArReconciliationView;
import com.huagong.erp.platform.finance.ledger.dto.BalanceSheetView;
import com.huagong.erp.platform.finance.ledger.dto.CashFlowView;
import com.huagong.erp.platform.finance.ledger.dto.EquityStatementView;
import com.huagong.erp.platform.finance.ledger.dto.FinancialReportRow;
import com.huagong.erp.platform.finance.ledger.dto.IncomeStatementView;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceRow;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceView;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表通过 SQL 聚合直接生成，避免把全部凭证加载进内存。
 */
@Service
@RequiredArgsConstructor
public class LedgerReportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal RECONCILIATION_TOLERANCE = new BigDecimal("0.005");

    private final JdbcTemplate jdbc;

    public TrialBalanceView trialBalance(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT e.account_id, e.account_code AS code, e.account_name AS name,
                       a.category, a.direction,
                       SUM(e.debit) AS debit_total, SUM(e.credit) AS credit_total
                FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id
                LEFT JOIN fin_account a ON a.id = e.account_id
                WHERE e.tenant_id = ? AND v.tenant_id = ? AND v.status = 'POSTED'
                  AND v.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (? IS NULL OR v.company_id = ?)
                  AND v.voucher_date BETWEEN ? AND ?
                GROUP BY e.account_id, e.account_code, e.account_name, a.category, a.direction
                ORDER BY e.account_code
                """, tenant, tenant, company, company, start, end);
        List<TrialBalanceRow> rows = new ArrayList<>();
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;
        for (Map<String, Object> record : records) {
            BigDecimal debit = decimal(record.get("debit_total")).setScale(4, RoundingMode.HALF_UP);
            BigDecimal credit = decimal(record.get("credit_total")).setScale(4, RoundingMode.HALF_UP);
            totalDebit = totalDebit.add(debit);
            totalCredit = totalCredit.add(credit);
            rows.add(new TrialBalanceRow(number(record.get("account_id")), string(record.get("code")),
                    string(record.get("name")), string(record.get("category")),
                    string(record.get("direction")), debit, credit, debit.subtract(credit)));
        }
        return new TrialBalanceView(start, end, totalDebit, totalCredit, rows);
    }

    public IncomeStatementView incomeStatement(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT e.account_code AS code, e.account_name AS name, a.category,
                       SUM(e.debit) AS debit_total, SUM(e.credit) AS credit_total
                FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id
                JOIN fin_account a ON a.id = e.account_id
                WHERE e.tenant_id = ? AND v.tenant_id = ? AND v.status = 'POSTED'
                  AND v.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (? IS NULL OR v.company_id = ?)
                  AND v.voucher_date BETWEEN ? AND ?
                  AND (v.source_type IS NULL OR v.source_type <> 'PROFIT_CLOSE')
                  AND a.category IN ('INCOME', 'EXPENSE')
                GROUP BY e.account_code, e.account_name, a.category
                ORDER BY e.account_code
                """, tenant, tenant, company, company, start, end);
        List<FinancialReportRow> rows = new ArrayList<>();
        BigDecimal revenue = ZERO;
        BigDecimal expense = ZERO;
        for (Map<String, Object> record : records) {
            BigDecimal debit = decimal(record.get("debit_total"));
            BigDecimal credit = decimal(record.get("credit_total"));
            String category = string(record.get("category"));
            BigDecimal amount;
            if ("INCOME".equals(category)) {
                amount = credit.subtract(debit);
                revenue = revenue.add(amount);
            } else {
                amount = debit.subtract(credit);
                expense = expense.add(amount);
            }
            if (amount.signum() != 0) {
                rows.add(new FinancialReportRow(string(record.get("code")), string(record.get("name")),
                        category, scale2(amount)));
            }
        }
        return new IncomeStatementView(start, end, scale2(revenue), scale2(expense),
                scale2(revenue.subtract(expense)), rows);
    }



    public EquityStatementView equityStatement(LocalDate asOf) {
        LocalDate end = asOf == null ? LocalDate.now() : asOf;
        LocalDate start = end.withDayOfYear(1);
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT a.id, a.code, a.name,
                       COALESCE(SUM(CASE WHEN v.voucher_date < ? THEN e.debit - e.credit ELSE 0 END), 0) AS prior,
                       COALESCE(SUM(CASE WHEN v.voucher_date >= ? THEN e.debit ELSE 0 END), 0) AS period_debit,
                       COALESCE(SUM(CASE WHEN v.voucher_date >= ? THEN e.credit ELSE 0 END), 0) AS period_credit
                FROM fin_account a
                LEFT JOIN fin_voucher_entry e ON e.account_id = a.id AND e.tenant_id = a.tenant_id
                  AND e.deleted_at IS NULL
                LEFT JOIN fin_voucher v ON v.id = e.voucher_id AND v.tenant_id = e.tenant_id
                  AND v.status = 'POSTED' AND v.deleted_at IS NULL
                  AND v.voucher_date <= ? AND (? IS NULL OR v.company_id = ?)
                WHERE a.tenant_id = ? AND a.deleted_at IS NULL AND a.category = 'EQUITY'
                GROUP BY a.id, a.code, a.name
                ORDER BY a.code
                """, start, start, start, end, company, company, tenant);
        List<EquityStatementView.EquityRow> rows = new ArrayList<>();
        BigDecimal openingTotal = ZERO;
        BigDecimal increaseTotal = ZERO;
        BigDecimal decreaseTotal = ZERO;
        BigDecimal endingTotal = ZERO;
        for (Map<String, Object> record : records) {
            BigDecimal opening = decimal(record.get("prior")).negate()
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal increase = decimal(record.get("period_credit")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal decrease = decimal(record.get("period_debit")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal ending = opening.add(increase).subtract(decrease);
            openingTotal = openingTotal.add(opening);
            increaseTotal = increaseTotal.add(increase);
            decreaseTotal = decreaseTotal.add(decrease);
            endingTotal = endingTotal.add(ending);
            rows.add(new EquityStatementView.EquityRow(string(record.get("code")),
                    string(record.get("name")), opening, increase, decrease, ending));
        }
        return new EquityStatementView(end, openingTotal, increaseTotal, decreaseTotal,
                endingTotal, rows);
    }

    public CashFlowView cashFlow(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT COALESCE(v.source_type, 'MANUAL') AS source_type,
                       SUM(e.debit - e.credit) AS net
                FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id
                JOIN fin_account a ON a.id = e.account_id
                WHERE e.tenant_id = ? AND v.tenant_id = ? AND v.status = 'POSTED'
                  AND v.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (? IS NULL OR v.company_id = ?)
                  AND v.voucher_date BETWEEN ? AND ?
                  AND (a.code LIKE '1001%' OR a.code LIKE '1002%' OR a.code LIKE '1012%')
                GROUP BY COALESCE(v.source_type, 'MANUAL')
                ORDER BY source_type
                """, tenant, tenant, company, company, start, end);
        List<CashFlowView.CashFlowRow> rows = new ArrayList<>();
        BigDecimal operating = ZERO;
        BigDecimal investing = ZERO;
        BigDecimal financing = ZERO;
        for (Map<String, Object> record : records) {
            String source = string(record.get("source_type"));
            BigDecimal amount = decimal(record.get("net")).setScale(2, RoundingMode.HALF_UP);
            String category = cashFlowCategory(source);
            switch (category) {
                case "INVESTING" -> investing = investing.add(amount);
                case "FINANCING" -> financing = financing.add(amount);
                default -> operating = operating.add(amount);
            }
            rows.add(new CashFlowView.CashFlowRow(source, sourceLabel(source), category, amount));
        }
        return new CashFlowView(start, end, operating, investing, financing,
                operating.add(investing).add(financing), rows);
    }

    private static String cashFlowCategory(String source) {
        if ("INVESTING".equals(source)) {
            return "INVESTING";
        }
        if ("FINANCING".equals(source)) {
            return "FINANCING";
        }
        return "OPERATING";
    }

    private static String sourceLabel(String source) {
        return switch (source) {
            case "SALES_RECEIPT" -> "销售收款";
            case "PURCHASE_PAYMENT" -> "采购付款";
            case "EXPENSE_PAYMENT" -> "费用报销付款";
            case "SALES_REFUND" -> "销售退款";
            case "PURCHASE_REFUND" -> "采购退款";
            case "MANUAL" -> "手工凭证";
            case "OPERATING" -> "经营活动";
            case "INVESTING" -> "投资活动";
            case "FINANCING" -> "筹资活动";
            default -> source;
        };
    }

    public BalanceSheetView balanceSheet(LocalDate asOf) {
        LocalDate end = asOf == null ? LocalDate.now() : asOf;
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT e.account_id, e.account_code AS code, e.account_name AS name, a.category,
                       SUM(e.debit) AS debit_total, SUM(e.credit) AS credit_total
                FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id
                LEFT JOIN fin_account a ON a.id = e.account_id
                WHERE e.tenant_id = ? AND v.tenant_id = ? AND v.status = 'POSTED'
                  AND v.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (? IS NULL OR v.company_id = ?)
                  AND v.voucher_date <= ?
                GROUP BY e.account_id, e.account_code, e.account_name, a.category
                """, tenant, tenant, company, company, end);
        Map<Long, AccountBalance> balances = new LinkedHashMap<>();
        for (Map<String, Object> record : records) {
            Long accountId = number(record.get("account_id"));
            AccountBalance balance = balances.computeIfAbsent(accountId,
                    id -> new AccountBalance(id, string(record.get("code")), string(record.get("name")),
                            string(record.get("category"))));
            balance.debit = balance.debit.add(decimal(record.get("debit_total")));
            balance.credit = balance.credit.add(decimal(record.get("credit_total")));
        }
        List<Map<String, Object>> openings = jdbc.queryForList("""
                SELECT o.account_id, a.code, a.name, a.category, o.debit_amount, o.credit_amount
                FROM fin_opening_balance o
                JOIN fin_account a ON a.id = o.account_id
                WHERE o.tenant_id = ? AND o.deleted_at IS NULL AND o.fiscal_year = ?
                  AND (? IS NULL OR o.company_id = ?)
                """, tenant, end.getYear(), company, company);
        for (Map<String, Object> record : openings) {
            Long accountId = number(record.get("account_id"));
            AccountBalance balance = balances.computeIfAbsent(accountId,
                    id -> new AccountBalance(id, string(record.get("code")), string(record.get("name")),
                            string(record.get("category"))));
            balance.debit = balance.debit.add(decimal(record.get("debit_amount")));
            balance.credit = balance.credit.add(decimal(record.get("credit_amount")));
        }

        List<FinancialReportRow> rows = new ArrayList<>();
        BigDecimal assets = ZERO;
        BigDecimal liabilities = ZERO;
        BigDecimal equity = ZERO;
        BigDecimal unclosedProfit = ZERO;
        for (AccountBalance balance : balances.values()) {
            String category = balance.category;
            if ("INCOME".equals(category)) {
                unclosedProfit = unclosedProfit.add(balance.credit.subtract(balance.debit));
                continue;
            }
            if ("EXPENSE".equals(category)) {
                unclosedProfit = unclosedProfit.subtract(balance.debit.subtract(balance.credit));
                continue;
            }
            BigDecimal amount;
            if ("ASSET".equals(category)) {
                amount = balance.debit.subtract(balance.credit);
                assets = assets.add(amount);
            } else if ("LIABILITY".equals(category)) {
                amount = balance.credit.subtract(balance.debit);
                liabilities = liabilities.add(amount);
            } else if ("EQUITY".equals(category)) {
                amount = balance.credit.subtract(balance.debit);
                equity = equity.add(amount);
            } else {
                continue;
            }
            if (amount.signum() != 0) {
                rows.add(new FinancialReportRow(balance.code, balance.name, category, scale2(amount)));
            }
        }
        if (unclosedProfit.signum() != 0) {
            rows.add(new FinancialReportRow("UNCLOSED", "本期未结转损益", "EQUITY", scale2(unclosedProfit)));
            equity = equity.add(unclosedProfit);
        }
        rows.sort(Comparator.comparing(FinancialReportRow::category).thenComparing(FinancialReportRow::code));
        return new BalanceSheetView(end, scale2(assets), scale2(liabilities), scale2(equity), rows);
    }

    /**
     * 应收账款辅助账（收款计划未收余额）与总账 1122 科目的期末余额对账。
     */
    public ArReconciliationView arReconciliation(LocalDate asOf) {
        LocalDate end = asOf == null ? LocalDate.now() : asOf;
        long tenant = TenantContext.getOrDefault();
        Long company = CompanyContext.get();
        BigDecimal glBalance = scale2(decimal(jdbc.queryForObject("""
                SELECT COALESCE(SUM(e.debit - e.credit), 0)
                FROM fin_voucher_entry e
                JOIN fin_voucher v ON v.id = e.voucher_id
                WHERE e.tenant_id = ? AND v.tenant_id = ? AND v.status = 'POSTED'
                  AND v.deleted_at IS NULL AND e.deleted_at IS NULL
                  AND (? IS NULL OR v.company_id = ?)
                  AND v.voucher_date <= ?
                  AND e.account_code = '1122'
                """, BigDecimal.class, tenant, tenant, company, company, end)));

        List<Map<String, Object>> records = jdbc.queryForList("""
                SELECT COALESCE(p.customer_id, c.customer_id) AS customer_id,
                       cu.name AS customer_name,
                       SUM(p.amount - p.received_amount) AS outstanding
                FROM sal_payment_plan p
                LEFT JOIN sal_contract c ON c.id = p.contract_id
                  AND c.tenant_id = p.tenant_id AND c.deleted_at IS NULL
                LEFT JOIN crm_customer cu ON cu.id = COALESCE(p.customer_id, c.customer_id)
                  AND cu.tenant_id = p.tenant_id AND cu.deleted_at IS NULL
                WHERE p.tenant_id = ? AND p.deleted_at IS NULL
                  AND p.status <> 'PAID'
                  AND p.amount > p.received_amount
                  AND (? IS NULL OR COALESCE(c.company_id, cu.company_id) = ?)
                GROUP BY COALESCE(p.customer_id, c.customer_id), cu.name
                HAVING SUM(p.amount - p.received_amount) <> 0
                ORDER BY outstanding DESC
                """, tenant, company, company);
        List<ArReconciliationView.ArReconciliationRow> rows = new ArrayList<>(records.size());
        BigDecimal subledgerBalance = ZERO;
        for (Map<String, Object> record : records) {
            BigDecimal outstanding = scale2(decimal(record.get("outstanding")));
            subledgerBalance = subledgerBalance.add(outstanding);
            rows.add(new ArReconciliationView.ArReconciliationRow(number(record.get("customer_id")),
                    string(record.get("customer_name")), outstanding));
        }
        BigDecimal subledger = scale2(subledgerBalance);
        BigDecimal difference = scale2(glBalance.subtract(subledger));
        boolean matched = difference.abs().compareTo(RECONCILIATION_TOLERANCE) < 0;
        return new ArReconciliationView(end, glBalance, subledger, difference, matched, rows);
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private String string(Object value) {
        return value == null ? null : value.toString();
    }

    private static class AccountBalance {
        private final Long accountId;
        private final String code;
        private final String name;
        private final String category;
        private BigDecimal debit = ZERO;
        private BigDecimal credit = ZERO;

        private AccountBalance(Long accountId, String code, String name, String category) {
            this.accountId = accountId;
            this.code = code;
            this.name = name;
            this.category = category;
        }
    }
}
