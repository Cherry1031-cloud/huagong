package com.huagong.erp.platform.sales.quotation.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.quotation.dto.QuotationQuery;
import com.huagong.erp.platform.sales.quotation.dto.QuotationRequest;
import com.huagong.erp.platform.sales.quotation.dto.QuotationView;
import com.huagong.erp.platform.sales.quotation.service.QuotationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sales/quotations")
@RequiredArgsConstructor
public class QuotationController {

    private final QuotationService quotationService;

    @GetMapping
    @RequiresPermission("sal:quotation:query")
    public Result<PageResult<QuotationView>> page(@Valid QuotationQuery query) {
        return Result.success(quotationService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:quotation:query")
    public Result<QuotationView> view(@PathVariable Long id) {
        return Result.success(quotationService.view(id));
    }

    @PostMapping
    @AuditLog(module = "quotation", action = "create")
    @RequiresPermission("sal:quotation:create")
    public Result<String> create(@Valid @RequestBody QuotationRequest request) {
        return Result.success(String.valueOf(quotationService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "quotation", action = "update")
    @RequiresPermission("sal:quotation:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody QuotationRequest request) {
        quotationService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "quotation", action = "delete")
    @RequiresPermission("sal:quotation:delete")
    public Result<Void> delete(@PathVariable Long id) {
        quotationService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    @AuditLog(module = "quotation", action = "submit")
    @RequiresPermission("sal:quotation:status")
    public Result<Void> submit(@PathVariable Long id) {
        quotationService.submit(id);
        return Result.success();
    }

    @PostMapping("/{id}/send")
    @AuditLog(module = "quotation", action = "send")
    @RequiresPermission("sal:quotation:status")
    public Result<Void> send(@PathVariable Long id) {
        quotationService.send(id);
        return Result.success();
    }

    @PostMapping("/{id}/accept")
    @AuditLog(module = "quotation", action = "accept")
    @RequiresPermission("sal:quotation:status")
    public Result<Void> accept(@PathVariable Long id) {
        quotationService.accept(id);
        return Result.success();
    }

    @PostMapping("/{id}/reject")
    @AuditLog(module = "quotation", action = "reject")
    @RequiresPermission("sal:quotation:status")
    public Result<Void> reject(@PathVariable Long id) {
        quotationService.reject(id);
        return Result.success();
    }

    @PostMapping("/{id}/convert")
    @AuditLog(module = "quotation", action = "convert")
    @RequiresPermission("sal:quotation:status")
    public Result<String> convert(@PathVariable Long id) {
        return Result.success(String.valueOf(quotationService.convert(id)));
    }
}
