package com.huagong.erp.platform.finance.ledger.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.ledger.dto.VoucherQuery;
import com.huagong.erp.platform.finance.ledger.dto.VoucherRequest;
import com.huagong.erp.platform.finance.ledger.dto.VoucherView;
import com.huagong.erp.platform.finance.ledger.service.VoucherService;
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
@RequestMapping("/api/v1/finance/vouchers")
@RequiredArgsConstructor
public class VoucherController {

    private final VoucherService voucherService;

    @GetMapping
    @RequiresPermission("fin:voucher:query")
    public Result<PageResult<VoucherView>> page(@Valid VoucherQuery query) {
        return Result.success(voucherService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("fin:voucher:query")
    public Result<VoucherView> view(@PathVariable Long id) {
        return Result.success(voucherService.view(id));
    }

    @PostMapping
    @AuditLog(module = "voucher", action = "create")
    @RequiresPermission("fin:voucher:create")
    public Result<String> create(@Valid @RequestBody VoucherRequest request) {
        return Result.success(String.valueOf(voucherService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "voucher", action = "update")
    @RequiresPermission("fin:voucher:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody VoucherRequest request) {
        voucherService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "voucher", action = "delete")
    @RequiresPermission("fin:voucher:delete")
    public Result<Void> delete(@PathVariable Long id) {
        voucherService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/post")
    @AuditLog(module = "voucher", action = "post")
    @RequiresPermission("fin:voucher:post")
    public Result<Void> post(@PathVariable Long id) {
        voucherService.post(id);
        return Result.success();
    }
}
