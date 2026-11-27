package com.huagong.erp.platform.finance.bank.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.bank.dto.BankChannelRequest;
import com.huagong.erp.platform.finance.bank.dto.BankChannelView;
import com.huagong.erp.platform.finance.bank.dto.BankSyncResult;
import com.huagong.erp.platform.finance.bank.service.BankChannelService;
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
@RequestMapping("/api/v1/finance/bank-channels")
@RequiredArgsConstructor
public class BankChannelController {

    private final BankChannelService bankChannelService;

    @GetMapping
    @RequiresPermission("fin:channel:query")
    public Result<PageResult<BankChannelView>> page(@Valid PageParam query) {
        return Result.success(bankChannelService.page(query));
    }

    @PostMapping
    @AuditLog(module = "bank_channel", action = "create")
    @RequiresPermission("fin:channel:save")
    public Result<String> create(@Valid @RequestBody BankChannelRequest request) {
        return Result.success(String.valueOf(bankChannelService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "bank_channel", action = "update")
    @RequiresPermission("fin:channel:save")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody BankChannelRequest request) {
        bankChannelService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "bank_channel", action = "delete")
    @RequiresPermission("fin:channel:save")
    public Result<Void> delete(@PathVariable Long id) {
        bankChannelService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/sync")
    @AuditLog(module = "bank_channel", action = "sync")
    @RequiresPermission("fin:channel:sync")
    public Result<BankSyncResult> sync(@PathVariable Long id) {
        return Result.success(bankChannelService.sync(id));
    }
}
