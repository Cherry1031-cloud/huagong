package com.huagong.erp.platform.finance.ledger.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.ledger.dto.ArReconciliationView;
import com.huagong.erp.platform.finance.ledger.dto.BalanceSheetView;
import com.huagong.erp.platform.finance.ledger.dto.CashFlowView;
import com.huagong.erp.platform.finance.ledger.dto.EquityStatementView;
import com.huagong.erp.platform.finance.ledger.dto.IncomeStatementView;
import com.huagong.erp.platform.finance.ledger.dto.TrialBalanceView;
import com.huagong.erp.platform.finance.ledger.service.LedgerReportService;
import com.huagong.erp.platform.finance.ledger.service.VoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/finance/ledger")
@RequiredArgsConstructor
public class LedgerController {

    private final LedgerReportService ledgerReportService;
    private final VoucherService voucherService;

    @PostMapping("/close-profit")
    @RequiresPermission("fin:ledger:close")
    public Result<String> closeProfit(@RequestParam String period) {
        return Result.success(String.valueOf(voucherService.closeProfit(period)));
    }

    @GetMapping("/income-statement")
    @RequiresPermission("fin:report:query")
    public Result<IncomeStatementView> incomeStatement(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(ledgerReportService.incomeStatement(from, to));
    }

    @GetMapping("/balance-sheet")
    @RequiresPermission("fin:report:query")
    public Result<BalanceSheetView> balanceSheet(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return Result.success(ledgerReportService.balanceSheet(asOf));
    }

    @GetMapping("/cash-flow")
    @RequiresPermission("fin:report:query")
    public Result<CashFlowView> cashFlow(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(ledgerReportService.cashFlow(from, to));
    }

    @GetMapping("/equity-statement")
    @RequiresPermission("fin:report:query")
    public Result<EquityStatementView> equityStatement(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return Result.success(ledgerReportService.equityStatement(asOf));
    }

    @GetMapping("/trial-balance")
    @RequiresPermission("fin:ledger:query")
    public Result<TrialBalanceView> trialBalance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Result.success(ledgerReportService.trialBalance(from, to));
    }

    @GetMapping("/ar-reconciliation")
    @RequiresPermission("fin:report:query")
    public Result<ArReconciliationView> arReconciliation(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return Result.success(ledgerReportService.arReconciliation(asOf));
    }
}
