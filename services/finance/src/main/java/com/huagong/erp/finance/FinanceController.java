package com.huagong.erp.finance;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance")
public class FinanceController {

    private final FinanceService service;

    public FinanceController(FinanceService service) {
        this.service = service;
    }

    @GetMapping("/accounts")
    public ApiResult<List<FinanceDtos.AccountView>> accounts() {
        return ApiResult.success(service.accounts());
    }

    @PostMapping("/accounts")
    public ApiResult<String> createAccount(
            @Valid @RequestBody FinanceDtos.AccountRequest request) {
        return ApiResult.success(String.valueOf(service.createAccount(request)));
    }

    @PutMapping("/accounts/{id}")
    public ApiResult<Void> updateAccount(
            @PathVariable long id, @Valid @RequestBody FinanceDtos.AccountRequest request) {
        service.updateAccount(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/accounts/{id}")
    public ApiResult<Void> deleteAccount(@PathVariable long id) {
        service.deleteAccount(id);
        return ApiResult.success();
    }

    @GetMapping("/receivables")
    public ApiResult<PageResult<FinanceDtos.ReceivableView>> receivables(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.receivables(query));
    }

    @PostMapping("/receivables")
    public ApiResult<String> createReceivable(
            @Valid @RequestBody FinanceDtos.ReceivableRequest request) {
        return ApiResult.success(String.valueOf(service.createReceivable(request)));
    }

    @PostMapping("/receivables/{id}/receipts")
    public ApiResult<Void> receipt(@PathVariable long id,
                                   @Valid @RequestBody FinanceDtos.ReceiptRequest request) {
        service.receipt(id, request);
        return ApiResult.success();
    }

    @GetMapping("/payables")
    public ApiResult<PageResult<FinanceDtos.PayableView>> payables(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.payables(query));
    }

    @PostMapping("/payables")
    public ApiResult<String> createPayable(
            @Valid @RequestBody FinanceDtos.PayableRequest request) {
        return ApiResult.success(String.valueOf(service.createPayable(request)));
    }

    @PostMapping("/payables/{id}/payments")
    public ApiResult<Void> payment(@PathVariable long id,
                                   @Valid @RequestBody FinanceDtos.PaymentRequest request) {
        service.payment(id, request);
        return ApiResult.success();
    }

    @GetMapping("/invoices")
    public ApiResult<PageResult<FinanceDtos.InvoiceView>> invoices(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.invoices(query));
    }

    @PostMapping("/invoices")
    public ApiResult<String> createInvoice(
            @Valid @RequestBody FinanceDtos.InvoiceRequest request) {
        return ApiResult.success(String.valueOf(service.createInvoice(request)));
    }

    @PutMapping("/invoices/{id}")
    public ApiResult<Void> updateInvoice(
            @PathVariable long id, @Valid @RequestBody FinanceDtos.InvoiceRequest request) {
        service.updateInvoice(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/invoices/{id}")
    public ApiResult<Void> deleteInvoice(@PathVariable long id) {
        service.deleteInvoice(id);
        return ApiResult.success();
    }

    @PostMapping("/invoices/{id}/verify")
    public ApiResult<FinanceDtos.InvoiceVerifyView> verifyInvoice(@PathVariable long id) {
        return ApiResult.success(service.verifyInvoice(id));
    }

    @GetMapping("/prepayments")
    public ApiResult<PageResult<FinanceDtos.PrepaymentView>> prepayments(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.prepayments(query));
    }

    @PostMapping("/prepayments")
    public ApiResult<String> createPrepayment(
            @Valid @RequestBody FinanceDtos.PrepaymentRequest request) {
        return ApiResult.success(String.valueOf(service.createPrepayment(request)));
    }

    @PostMapping("/prepayments/{id}/usages")
    public ApiResult<Void> usePrepayment(
            @PathVariable long id,
            @Valid @RequestBody FinanceDtos.PrepaymentUsageRequest request) {
        service.usePrepayment(id, request);
        return ApiResult.success();
    }

    @GetMapping("/refunds")
    public ApiResult<PageResult<FinanceDtos.RefundView>> refunds(@Valid FinanceQuery query) {
        return ApiResult.success(service.refunds(query));
    }

    @PostMapping("/refunds")
    public ApiResult<String> createRefund(
            @Valid @RequestBody FinanceDtos.RefundRequest request) {
        return ApiResult.success(String.valueOf(service.createRefund(request)));
    }

    @PostMapping("/refunds/{id}/approve")
    public ApiResult<Void> approveRefund(@PathVariable long id) {
        service.approveRefund(id);
        return ApiResult.success();
    }

    @PostMapping("/refunds/{id}/reject")
    public ApiResult<Void> rejectRefund(@PathVariable long id) {
        service.rejectRefund(id);
        return ApiResult.success();
    }

    @PostMapping("/refunds/{id}/pay")
    public ApiResult<Void> payRefund(@PathVariable long id) {
        service.payRefund(id);
        return ApiResult.success();
    }

    @GetMapping("/estimated-payables")
    public ApiResult<PageResult<FinanceDtos.EstimatedPayableView>> estimatedPayables(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.estimatedPayables(query));
    }

    @PostMapping("/estimated-payables")
    public ApiResult<String> createEstimatedPayable(
            @Valid @RequestBody FinanceDtos.EstimatedPayableRequest request) {
        return ApiResult.success(String.valueOf(service.createEstimatedPayable(request)));
    }

    @PostMapping("/estimated-payables/{id}/offsets")
    public ApiResult<Void> offsetEstimatedPayable(
            @PathVariable long id,
            @Valid @RequestBody FinanceDtos.EstimatedOffsetRequest request) {
        service.offsetEstimatedPayable(id, request);
        return ApiResult.success();
    }

    @GetMapping("/expenses")
    public ApiResult<PageResult<FinanceDtos.ExpenseView>> expenses(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.expenses(query));
    }

    @GetMapping("/expenses/{id}")
    public ApiResult<FinanceDtos.ExpenseView> expense(@PathVariable long id) {
        return ApiResult.success(service.expense(id));
    }

    @PostMapping("/expenses")
    public ApiResult<String> createExpense(
            @Valid @RequestBody FinanceDtos.ExpenseRequest request) {
        return ApiResult.success(String.valueOf(service.createExpense(request)));
    }

    @PutMapping("/expenses/{id}")
    public ApiResult<Void> updateExpense(
            @PathVariable long id, @Valid @RequestBody FinanceDtos.ExpenseRequest request) {
        service.updateExpense(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/expenses/{id}")
    public ApiResult<Void> deleteExpense(@PathVariable long id) {
        service.deleteExpense(id);
        return ApiResult.success();
    }

    @PostMapping("/expenses/{id}/submit")
    public ApiResult<Void> submitExpense(@PathVariable long id) {
        service.submitExpense(id);
        return ApiResult.success();
    }

    @PostMapping("/expenses/{id}/approve")
    public ApiResult<Void> approveExpense(@PathVariable long id) {
        service.approveExpense(id);
        return ApiResult.success();
    }

    @PostMapping("/expenses/{id}/pay")
    public ApiResult<Void> payExpense(@PathVariable long id) {
        service.payExpense(id);
        return ApiResult.success();
    }

    @GetMapping("/vouchers")
    public ApiResult<PageResult<FinanceDtos.VoucherView>> vouchers(
            @Valid FinanceQuery query) {
        return ApiResult.success(service.vouchers(query));
    }

    @GetMapping("/vouchers/{id}")
    public ApiResult<FinanceDtos.VoucherView> voucher(@PathVariable long id) {
        return ApiResult.success(service.voucher(id));
    }

    @PostMapping("/vouchers")
    public ApiResult<String> createVoucher(
            @Valid @RequestBody FinanceDtos.VoucherRequest request) {
        return ApiResult.success(String.valueOf(service.createVoucher(request)));
    }

    @PutMapping("/vouchers/{id}")
    public ApiResult<Void> updateVoucher(
            @PathVariable long id, @Valid @RequestBody FinanceDtos.VoucherRequest request) {
        service.updateVoucher(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/vouchers/{id}")
    public ApiResult<Void> deleteVoucher(@PathVariable long id) {
        service.deleteVoucher(id);
        return ApiResult.success();
    }

    @PostMapping("/vouchers/{id}/post")
    public ApiResult<Void> postVoucher(@PathVariable long id) {
        service.postVoucher(id);
        return ApiResult.success();
    }

    @GetMapping("/trial-balance")
    public ApiResult<List<FinanceDtos.TrialBalanceRow>> trialBalance(
            @RequestParam(required = false) String period) {
        return ApiResult.success(service.trialBalance(period));
    }

    @GetMapping("/periods")
    public ApiResult<List<FinanceDtos.PeriodView>> periods() {
        return ApiResult.success(service.periods());
    }

    @PostMapping("/periods/{period}/close")
    public ApiResult<Void> closePeriod(@PathVariable String period) {
        service.closePeriod(period);
        return ApiResult.success();
    }

    @PostMapping("/periods/{period}/reopen")
    public ApiResult<Void> reopenPeriod(@PathVariable String period) {
        service.reopenPeriod(period);
        return ApiResult.success();
    }
}
