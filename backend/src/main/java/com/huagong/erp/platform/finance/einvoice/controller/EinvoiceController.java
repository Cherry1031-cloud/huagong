package com.huagong.erp.platform.finance.einvoice.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceIssueRequest;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceQuery;
import com.huagong.erp.platform.finance.einvoice.dto.EinvoiceView;
import com.huagong.erp.platform.finance.einvoice.service.EinvoiceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/einvoices")
@RequiredArgsConstructor
public class EinvoiceController {

    private final EinvoiceService einvoiceService;

    @GetMapping
    @RequiresPermission("fin:einvoice:query")
    public Result<PageResult<EinvoiceView>> page(@Valid EinvoiceQuery query) {
        return Result.success(einvoiceService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("fin:einvoice:query")
    public Result<EinvoiceView> view(@PathVariable Long id) {
        return Result.success(einvoiceService.view(id));
    }

    @PostMapping("/issue")
    @AuditLog(module = "einvoice", action = "issue")
    @RequiresPermission("fin:einvoice:issue")
    public Result<String> issue(@Valid @RequestBody EinvoiceIssueRequest request) {
        return Result.success(String.valueOf(einvoiceService.issue(request)));
    }

    @PostMapping("/{id}/void")
    @AuditLog(module = "einvoice", action = "void")
    @RequiresPermission("fin:einvoice:void")
    public Result<Void> voidInvoice(@PathVariable Long id) {
        einvoiceService.voidInvoice(id);
        return Result.success();
    }
}
