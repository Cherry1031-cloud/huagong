package com.huagong.erp.platform.sales.aftersale.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleQuery;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleRequest;
import com.huagong.erp.platform.sales.aftersale.dto.AfterSaleView;
import com.huagong.erp.platform.sales.aftersale.service.AfterSaleService;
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
@RequestMapping("/api/v1/sales/after-sales")
@RequiredArgsConstructor
public class AfterSaleController {

    private final AfterSaleService afterSaleService;

    @GetMapping
    @RequiresPermission("sal:aftersale:query")
    public Result<PageResult<AfterSaleView>> page(@Valid AfterSaleQuery query) {
        return Result.success(afterSaleService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:aftersale:query")
    public Result<AfterSaleView> view(@PathVariable Long id) {
        return Result.success(afterSaleService.view(id));
    }

    @PostMapping
    @AuditLog(module = "after_sale", action = "create")
    @RequiresPermission("sal:aftersale:create")
    public Result<String> create(@Valid @RequestBody AfterSaleRequest request) {
        return Result.success(String.valueOf(afterSaleService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "after_sale", action = "update")
    @RequiresPermission("sal:aftersale:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AfterSaleRequest request) {
        afterSaleService.update(id, request);
        return Result.success();
    }

    @PostMapping("/{id}/confirm-exchange")
    @AuditLog(module = "after_sale", action = "confirm_exchange")
    @RequiresPermission("sal:aftersale:update")
    public Result<Void> confirmExchange(@PathVariable Long id) {
        afterSaleService.confirmExchange(id);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "after_sale", action = "delete")
    @RequiresPermission("sal:aftersale:delete")
    public Result<Void> delete(@PathVariable Long id) {
        afterSaleService.delete(id);
        return Result.success();
    }
}
