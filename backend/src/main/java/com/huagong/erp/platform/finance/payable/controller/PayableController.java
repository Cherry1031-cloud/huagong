package com.huagong.erp.platform.finance.payable.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.payable.dto.PayableQuery;
import com.huagong.erp.platform.finance.payable.dto.PayableView;
import com.huagong.erp.platform.finance.payable.dto.PaymentRecordView;
import com.huagong.erp.platform.finance.payable.dto.PaymentRequest;
import com.huagong.erp.platform.finance.payable.dto.PaymentResult;
import com.huagong.erp.platform.finance.payable.service.PayableService;
import com.huagong.erp.platform.export.service.ExportService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/payables")
@RequiredArgsConstructor
public class PayableController {

    private final PayableService payableService;
    private final ExportService exportService;

    @GetMapping
    @RequiresPermission("fin:payable:query")
    public Result<PageResult<PayableView>> page(@Valid PayableQuery query) {
        return Result.success(payableService.page(query));
    }

    @GetMapping("/export")
    @RequiresPermission("fin:payable:query")
    public void export(@Valid PayableQuery query, HttpServletResponse response) throws IOException {
        exportService.exportPayables(query.getKeyword(), query.getStatus(), response);
    }

    @GetMapping("/{id}/payments")
    @RequiresPermission("fin:payable:query")
    public Result<List<PaymentRecordView>> payments(@PathVariable Long id) {
        return Result.success(payableService.payments(id));
    }

    @PostMapping("/{id}/payments")
    @AuditLog(module = "payable", action = "pay")
    @RequiresPermission("fin:payable:pay")
    public Result<PaymentResult> pay(@PathVariable Long id, @Valid @RequestBody PaymentRequest request) {
        return Result.success(payableService.pay(id, request));
    }
}
