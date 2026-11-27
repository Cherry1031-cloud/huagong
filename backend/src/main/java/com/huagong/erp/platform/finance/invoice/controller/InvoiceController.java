package com.huagong.erp.platform.finance.invoice.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceQuery;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconView;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceRequest;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceView;
import com.huagong.erp.platform.finance.invoice.service.InvoiceReconciliationService;
import com.huagong.erp.platform.finance.invoice.service.InvoiceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final InvoiceReconciliationService reconciliationService;

    @GetMapping
    @RequiresPermission("fin:invoice:query")
    public Result<PageResult<InvoiceView>> page(@Valid InvoiceQuery query) {
        return Result.success(invoiceService.page(query));
    }

    @GetMapping("/reconciliation")
    @RequiresPermission("fin:invoice:query")
    public Result<InvoiceReconView> reconciliation(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Result.success(reconciliationService.reconciliation(keyword));
    }

    @GetMapping("/{id}")
    @RequiresPermission("fin:invoice:query")
    public Result<InvoiceView> view(@PathVariable Long id) {
        return Result.success(invoiceService.view(id));
    }

    @PostMapping
    @AuditLog(module = "invoice", action = "create")
    @RequiresPermission("fin:invoice:create")
    public Result<String> create(@Valid @RequestBody InvoiceRequest request) {
        return Result.success(String.valueOf(invoiceService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "invoice", action = "update")
    @RequiresPermission("fin:invoice:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody InvoiceRequest request) {
        invoiceService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "invoice", action = "delete")
    @RequiresPermission("fin:invoice:delete")
    public Result<Void> delete(@PathVariable Long id) {
        invoiceService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/void")
    @AuditLog(module = "invoice", action = "void")
    @RequiresPermission("fin:invoice:update")
    public Result<Void> voidInvoice(@PathVariable Long id) {
        invoiceService.voidInvoice(id);
        return Result.success();
    }
}
