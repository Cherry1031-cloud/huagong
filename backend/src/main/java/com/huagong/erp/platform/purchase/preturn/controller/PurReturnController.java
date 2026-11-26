package com.huagong.erp.platform.purchase.preturn.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnQuery;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnRequest;
import com.huagong.erp.platform.purchase.preturn.dto.ReturnView;
import com.huagong.erp.platform.purchase.preturn.service.PurReturnService;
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
@RequestMapping("/api/v1/purchase/returns")
@RequiredArgsConstructor
public class PurReturnController {

    private final PurReturnService returnService;

    @GetMapping
    @RequiresPermission("pur:return:query")
    public Result<PageResult<ReturnView>> page(@Valid ReturnQuery query) {
        return Result.success(returnService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("pur:return:query")
    public Result<ReturnView> view(@PathVariable Long id) {
        return Result.success(returnService.view(id));
    }

    @PostMapping
    @AuditLog(module = "purchase_return", action = "create")
    @RequiresPermission("pur:return:create")
    public Result<String> create(@Valid @RequestBody ReturnRequest request) {
        return Result.success(String.valueOf(returnService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "purchase_return", action = "update")
    @RequiresPermission("pur:return:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ReturnRequest request) {
        returnService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "purchase_return", action = "delete")
    @RequiresPermission("pur:return:delete")
    public Result<Void> delete(@PathVariable Long id) {
        returnService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "purchase_return", action = "confirm")
    @RequiresPermission("pur:return:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        returnService.confirm(id);
        return Result.success();
    }
}
