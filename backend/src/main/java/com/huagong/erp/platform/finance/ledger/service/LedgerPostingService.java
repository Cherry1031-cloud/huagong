package com.huagong.erp.platform.finance.ledger.service;

import com.huagong.erp.platform.finance.expense.entity.FinExpense;
import com.huagong.erp.platform.finance.ledger.dto.SystemVoucherLine;
import com.huagong.erp.platform.finance.payable.entity.FinPayable;
import com.huagong.erp.platform.finance.payable.entity.FinPaymentRecord;
import com.huagong.erp.platform.purchase.preturn.entity.PurReturn;
import com.huagong.erp.platform.sales.contract.entity.SalContract;
import com.huagong.erp.platform.sales.delivery.entity.SalDelivery;
import com.huagong.erp.platform.sales.payment.entity.SalReceiptRecord;
import com.huagong.erp.platform.sales.sreturn.entity.SalRefund;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturn;
import com.huagong.erp.platform.sales.sreturn.entity.SalReturnItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 业务单据自动记账。所有金额均按本位币入账。
 */
@Service
@RequiredArgsConstructor
public class LedgerPostingService {

    private static final String BANK = "1002";
    private static final String AR = "1122";
    private static final String AP = "2202";
    private static final String TAX = "2221";
    private static final String INVENTORY = "1405";
    private static final String REVENUE = "6001";
    private static final String COST = "6401";
    private static final String MANAGEMENT_EXPENSE = "6602";
    private static final String FINANCE_EXPENSE = "6603";
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final VoucherService voucherService;

    public void postSalesReceipt(SalReceiptRecord record, Long companyId) {
        BigDecimal amount = nz(record.getAmount());
        if (amount.signum() <= 0) {
            return;
        }
        voucherService.postSystemVoucher(date(record.getReceiveDate()), "SALES_RECEIPT", record.getId(),
                "收款 " + record.getPlanId(), "销售收款",
                List.of(new SystemVoucherLine(BANK, "销售收款", amount, ZERO),
                        new SystemVoucherLine(AR, "销售收款", ZERO, amount)), companyId);
    }

    public void postPurchasePayment(FinPaymentRecord record, FinPayable payable) {
        BigDecimal amount = nz(record.getAmount());
        if (amount.signum() <= 0) {
            return;
        }
        BigDecimal apAmount = nz(record.getApAmount()).signum() > 0
                ? record.getApAmount() : amount;
        BigDecimal bankAmount = nz(record.getBaseAmount()).signum() > 0
                ? record.getBaseAmount() : amount;
        BigDecimal fx = bankAmount.subtract(apAmount);
        List<SystemVoucherLine> lines = new java.util.ArrayList<>();
        lines.add(new SystemVoucherLine(AP, "采购付款", apAmount, ZERO));
        lines.add(new SystemVoucherLine(BANK, "采购付款", ZERO, bankAmount));
        if (fx.signum() > 0) {
            lines.add(new SystemVoucherLine(FINANCE_EXPENSE, "汇兑损失", fx, ZERO));
        } else if (fx.signum() < 0) {
            lines.add(new SystemVoucherLine(FINANCE_EXPENSE, "汇兑收益", ZERO, fx.abs()));
        }
        voucherService.postSystemVoucher(date(record.getPayDate()), "PURCHASE_PAYMENT", record.getId(),
                payable.getOrderCode(), "采购付款", lines, payable.getCompanyId());
    }

    /** Approval accrues the expense: debit expense, credit accounts payable. */
    public void postExpenseAccrual(FinExpense expense) {
        BigDecimal amount = nz(expense.getTotalAmount());
        if (amount.signum() <= 0) {
            return;
        }
        LocalDate date = expense.getExpenseDate() == null ? LocalDate.now() : expense.getExpenseDate();
        voucherService.postSystemVoucher(date, "EXPENSE_ACCRUAL", expense.getId(), expense.getCode(),
                "费用报销入账",
                List.of(new SystemVoucherLine(MANAGEMENT_EXPENSE, expense.getTitle(), amount, ZERO),
                        new SystemVoucherLine(AP, expense.getTitle(), ZERO, amount)), expense.getCompanyId());
    }

    /** Payment settles the payable: debit accounts payable, credit bank. */
    public void postExpensePayment(FinExpense expense) {
        BigDecimal amount = nz(expense.getTotalAmount());
        if (amount.signum() <= 0) {
            return;
        }
        LocalDate date = expense.getPaidAt() == null
                ? LocalDate.now() : expense.getPaidAt().toLocalDate();
        voucherService.postSystemVoucher(date, "EXPENSE_PAYMENT", expense.getId(), expense.getCode(),
                "费用报销付款",
                List.of(new SystemVoucherLine(AP, expense.getTitle(), amount, ZERO),
                        new SystemVoucherLine(BANK, expense.getTitle(), ZERO, amount)), expense.getCompanyId());
    }

    /** Payroll payout: Dr Management Expense, Cr Bank Deposit (net salary paid). Idempotent per payroll id. */
    public void postPayrollPayment(com.huagong.erp.platform.performance.payroll.entity.HrPayroll payroll) {
        BigDecimal amount = nz(payroll.getNetAmount());
        if (amount.signum() <= 0) {
            return;
        }
        voucherService.postSystemVoucher(LocalDate.now(), "PAYROLL_PAYMENT", payroll.getId(),
                "PAY-" + payroll.getPeriod() + "-" + payroll.getId(),
                "工资发放-" + (payroll.getEmployeeName() == null ? payroll.getId() : payroll.getEmployeeName()),
                List.of(new SystemVoucherLine(MANAGEMENT_EXPENSE, "工资薪酬费用", amount, ZERO),
                        new SystemVoucherLine(BANK, "工资银行发放", ZERO, amount)), payroll.getCompanyId());
    }

    public void postSalesDelivery(SalDelivery delivery, Long companyId) {
        BigDecimal cost = nz(delivery.getTotalCost());
        if (cost.signum() <= 0) {
            return;
        }
        voucherService.postSystemVoucher(date(delivery.getDeliveryDate()), "SALES_DELIVERY",
                delivery.getId(), delivery.getCode(), "销售出库成本",
                List.of(new SystemVoucherLine(COST, "销售出库成本", cost, ZERO),
                        new SystemVoucherLine(INVENTORY, "销售出库成本", ZERO, cost)), companyId);
    }

    /** Revenue recognition on outbound delivery: Dr Accounts Receivable (tax-incl), Cr Revenue + Output VAT. */
    public void postSalesDeliveryRevenue(SalDelivery delivery, SalContract contract) {
        BigDecimal total = nz(delivery.getTotalAmount());
        if (total.signum() <= 0 || contract == null) {
            return;
        }
        BigDecimal taxRate = nz(contract.getTaxRate());
        BigDecimal excl = total.divide(BigDecimal.ONE.add(taxRate), 4, RoundingMode.HALF_UP);
        BigDecimal tax = total.subtract(excl);
        List<SystemVoucherLine> lines = new ArrayList<>();
        lines.add(new SystemVoucherLine(AR, "销售出库确认应收", total, ZERO));
        if (excl.signum() > 0) {
            lines.add(new SystemVoucherLine(REVENUE, "销售出库确认收入", ZERO, excl));
        }
        if (tax.signum() > 0) {
            lines.add(new SystemVoucherLine(TAX, "销售出库销项税额", ZERO, tax));
        }
        voucherService.postSystemVoucher(date(delivery.getDeliveryDate()), "SALES_DELIVERY_REVENUE",
                delivery.getId(), delivery.getCode(), "销售出库确认收入与应收", lines, contract.getCompanyId());
    }

    /** Payout to a customer who already paid for returned goods: Dr AR (offset credit balance), Cr Bank. */
    public void postCustomerRefund(SalRefund refund, Long companyId) {
        BigDecimal amount = nz(refund.getAmount());
        if (amount.signum() <= 0) {
            return;
        }
        voucherService.postSystemVoucher(LocalDate.now(), "SALES_REFUND_PAY", refund.getId(),
                refund.getCode(), "客户退货退款",
                List.of(new SystemVoucherLine(AR, "客户退货退款", amount, ZERO),
                        new SystemVoucherLine(BANK, "客户退货退款", ZERO, amount)), companyId);
    }

    public void postSalesReturn(SalReturn doc, List<SalReturnItem> items, SalContract contract) {
        BigDecimal total = nz(doc.getTotalAmount());
        BigDecimal cost = items.stream()
                .map(item -> nz(item.getCostPrice()).multiply(nz(item.getQuantity())))
                .reduce(ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
        List<SystemVoucherLine> lines = new ArrayList<>();
        if (contract != null && total.signum() > 0) {
            BigDecimal taxRate = nz(contract.getTaxRate());
            BigDecimal excl = total.divide(BigDecimal.ONE.add(taxRate), 4, RoundingMode.HALF_UP);
            BigDecimal tax = total.subtract(excl);
            lines.add(new SystemVoucherLine(REVENUE, "销售退货冲减收入", excl, ZERO));
            if (tax.signum() > 0) {
                lines.add(new SystemVoucherLine(TAX, "销售退货冲减销项税", tax, ZERO));
            }
            lines.add(new SystemVoucherLine(AR, "销售退货冲减应收", ZERO, total));
        }
        if (cost.signum() > 0) {
            lines.add(new SystemVoucherLine(INVENTORY, "销售退货入库", cost, ZERO));
            lines.add(new SystemVoucherLine(COST, "销售退货冲减成本", ZERO, cost));
        }
        voucherService.postSystemVoucher(date(doc.getReturnDate()), "SALES_RETURN", doc.getId(),
                doc.getCode(), "销售退货", lines,
                contract == null ? null : contract.getCompanyId());
    }

    public void postPurchaseReturn(PurReturn doc, BigDecimal cost, Long companyId) {
        if (doc.getPurchaseOrderId() == null) {
            return;
        }
        BigDecimal amount = nz(doc.getTotalAmount());
        BigDecimal inventoryCost = nz(cost);
        if (amount.signum() <= 0 && inventoryCost.signum() <= 0) {
            return;
        }
        List<SystemVoucherLine> lines = new ArrayList<>();
        lines.add(new SystemVoucherLine(AP, "采购退货冲减应付", amount, ZERO));
        lines.add(new SystemVoucherLine(INVENTORY, "采购退货出库", ZERO, inventoryCost));
        BigDecimal diff = amount.subtract(inventoryCost);
        if (diff.signum() > 0) {
            lines.add(new SystemVoucherLine(COST, "采购退货成本差异", ZERO, diff));
        } else if (diff.signum() < 0) {
            lines.add(new SystemVoucherLine(COST, "采购退货成本差异", diff.abs(), ZERO));
        }
        voucherService.postSystemVoucher(date(doc.getReturnDate()), "PURCHASE_RETURN", doc.getId(),
                doc.getCode(), "采购退货", lines, companyId);
    }

    private LocalDate date(LocalDate date) {
        return date == null ? LocalDate.now() : date;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
