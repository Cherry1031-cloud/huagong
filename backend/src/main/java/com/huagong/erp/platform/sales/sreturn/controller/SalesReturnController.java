package com.huagong.erp.platform.sales.sreturn.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.sreturn.dto.ReturnableItemView;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnQuery;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnRequest;
import com.huagong.erp.platform.sales.sreturn.dto.SalesReturnView;
import com.huagong.erp.platform.sales.sreturn.service.SalesReturnService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/sales/returns")
@RequiredArgsConstructor
public class SalesReturnController {

    private final SalesReturnService returnService;

    @GetMapping
    @RequiresPermission("sal:return:query")
    public Result<PageResult<SalesReturnView>> page(@Valid SalesReturnQuery query) {
        return Result.success(returnService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:return:query")
    public Result<SalesReturnView> view(@PathVariable Long id) {
        return Result.success(returnService.view(id));
    }

    @GetMapping("/returnable/{contractId}")
    @RequiresPermission("sal:return:query")
    public Result<List<ReturnableItemView>> returnable(@PathVariable Long contractId) {
        return Result.success(returnService.returnable(contractId));
    }

    @PostMapping
    @AuditLog(module = "sales_return", action = "create")
    @RequiresPermission("sal:return:create")
    public Result<String> create(@Valid @RequestBody SalesReturnRequest request) {
        return Result.success(String.valueOf(returnService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "sales_return", action = "update")
    @RequiresPermission("sal:return:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody SalesReturnRequest request) {
        returnService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "sales_return", action = "delete")
    @RequiresPermission("sal:return:delete")
    public Result<Void> delete(@PathVariable Long id) {
        returnService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/withdraw")
    @AuditLog(module = "sales_return", action = "withdraw")
    @RequiresPermission("sal:return:update")
    public Result<Void> withdraw(@PathVariable Long id) {
        returnService.withdraw(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "sales_return", action = "confirm")
    @RequiresPermission("sal:return:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        returnService.confirm(id);
        return Result.success();
    }

    @GetMapping("/refunds/list")
    @RequiresPermission("sal:return:query")
    public Result<PageResult<com.huagong.erp.platform.sales.sreturn.dto.RefundView>> refunds(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Integer current,
            @RequestParam(required = false) Integer size) {
        return Result.success(returnService.refunds(status, customerId, current, size));
    }

    @PostMapping("/refunds/{id}/pay")
    @AuditLog(module = "sales_return", action = "refund_pay")
    @RequiresPermission("sal:refund:pay")
    public Result<Void> payRefund(@PathVariable Long id) {
        returnService.payRefund(id);
        return Result.success();
    }
}
