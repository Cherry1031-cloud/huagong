package com.huagong.erp.platform.finance.invoice.controller;

import com.alibaba.excel.EasyExcel;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconExportRow;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceMatchView;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceQuery;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceReconView;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceRequest;
import com.huagong.erp.platform.finance.invoice.dto.InvoiceView;
import com.huagong.erp.platform.finance.invoice.service.InvoiceMatchService;
import com.huagong.erp.platform.finance.invoice.service.InvoiceReconciliationService;
import com.huagong.erp.platform.finance.invoice.service.InvoiceService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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
    private final InvoiceMatchService matchService;

    @GetMapping
    @RequiresPermission("fin:invoice:query")
    public Result<PageResult<InvoiceView>> page(@Valid InvoiceQuery query) {
        return Result.success(invoiceService.page(query));
    }

    @GetMapping("/reconciliation")
    @RequiresPermission("fin:invoice:query")
    public Result<InvoiceReconView> reconciliation(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate to) {
        return Result.success(reconciliationService.reconciliation(keyword, from, to));
    }

    @GetMapping("/reconciliation/export")
    @RequiresPermission("fin:invoice:query")
    public void exportReconciliation(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate from,
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate to,
            HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding(java.nio.charset.StandardCharsets.UTF_8.name());
        String fileName = java.net.URLEncoder.encode("发票应收对账.xlsx",
                java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + fileName);
        EasyExcel.write(response.getOutputStream(), InvoiceReconExportRow.class)
                .sheet("发票应收对账")
                .doWrite(reconciliationService.exportRows(keyword, from, to));
    }

    @GetMapping("/{id}/matching")
    @RequiresPermission("fin:invoice:query")
    public Result<InvoiceMatchView> matching(@PathVariable Long id) {
        return Result.success(matchService.view(id));
    }

    @GetMapping("/{id}/matching/receipts")
    @RequiresPermission("fin:invoice:query")
    public Result<java.util.List<com.huagong.erp.platform.finance.invoice.dto.ReceiptOption>> receiptOptions(
            @PathVariable Long id) {
        return Result.success(matchService.receiptOptions(id));
    }

    @PostMapping("/{id}/matching/auto")
    @AuditLog(module = "invoice", action = "auto-match")
    @RequiresPermission("fin:invoice:update")
    public Result<InvoiceMatchView> autoMatch(@PathVariable Long id) {
        return Result.success(matchService.autoMatch(id));
    }

    @PostMapping("/{id}/matching")
    @AuditLog(module = "invoice", action = "manual-match")
    @RequiresPermission("fin:invoice:update")
    public Result<InvoiceMatchView> manualMatch(@PathVariable Long id,
                                                @Valid @RequestBody
                                                com.huagong.erp.platform.finance.invoice.dto.ManualMatchRequest request) {
        return Result.success(matchService.manualMatch(id, request.receiptId(), request.amount()));
    }

    @DeleteMapping("/{id}/matching")
    @AuditLog(module = "invoice", action = "clear-match")
    @RequiresPermission("fin:invoice:update")
    public Result<Void> clearMatching(@PathVariable Long id) {
        matchService.clear(id);
        return Result.success();
    }

    @PostMapping("/{id}/red")
    @AuditLog(module = "invoice", action = "red")
    @RequiresPermission("fin:invoice:update")
    public Result<String> redInvoice(@PathVariable Long id,
                                     @RequestParam(required = false) String reason) {
        return Result.success(String.valueOf(invoiceService.redInvoice(id, reason)));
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
