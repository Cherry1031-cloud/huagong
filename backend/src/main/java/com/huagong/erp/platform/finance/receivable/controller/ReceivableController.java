package com.huagong.erp.platform.finance.receivable.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableQuery;
import com.huagong.erp.platform.finance.receivable.dto.ReceivableView;
import com.huagong.erp.platform.finance.receivable.dto.ReceiveResult;
import com.huagong.erp.platform.finance.receivable.service.ReceivableService;
import com.huagong.erp.platform.export.service.ExportService;
import com.huagong.erp.platform.sales.payment.dto.ReceiveRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/receivables")
@RequiredArgsConstructor
public class ReceivableController {

    private final ReceivableService receivableService;
    private final ExportService exportService;

    @GetMapping
    @RequiresPermission("fin:receivable:query")
    public Result<PageResult<ReceivableView>> page(@Valid ReceivableQuery query) {
        return Result.success(receivableService.page(query));
    }

    @GetMapping("/export")
    @RequiresPermission("fin:receivable:query")
    public void export(@Valid ReceivableQuery query, HttpServletResponse response) throws IOException {
        exportService.exportReceivables(query.getKeyword(), query.getStatus(), response);
    }

    @PostMapping("/{id}/receive")
    @AuditLog(module = "receivable", action = "receive")
    @RequiresPermission("fin:receivable:receive")
    public Result<ReceiveResult> receive(@PathVariable Long id, @Valid @RequestBody ReceiveRequest request) {
        return Result.success(receivableService.receive(id, request));
    }
}
