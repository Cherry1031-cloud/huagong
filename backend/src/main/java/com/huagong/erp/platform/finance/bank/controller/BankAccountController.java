package com.huagong.erp.platform.finance.bank.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.bank.dto.BankAccountRequest;
import com.huagong.erp.platform.finance.bank.dto.BankAccountView;
import com.huagong.erp.platform.finance.bank.service.BankAccountService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/finance/bank-accounts")
@RequiredArgsConstructor
public class BankAccountController {

    private final BankAccountService bankAccountService;

    @GetMapping
    @RequiresPermission("fin:bank:query")
    public Result<PageResult<BankAccountView>> page(@Valid PageParam query) {
        return Result.success(bankAccountService.page(query));
    }

    @GetMapping("/options")
    @RequiresPermission("fin:bank:query")
    public Result<List<BankAccountView>> options() {
        return Result.success(bankAccountService.options());
    }

    @PostMapping
    @AuditLog(module = "bank_account", action = "create")
    @RequiresPermission("fin:bank:create")
    public Result<String> create(@Valid @RequestBody BankAccountRequest request) {
        return Result.success(String.valueOf(bankAccountService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "bank_account", action = "update")
    @RequiresPermission("fin:bank:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody BankAccountRequest request) {
        bankAccountService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "bank_account", action = "delete")
    @RequiresPermission("fin:bank:delete")
    public Result<Void> delete(@PathVariable Long id) {
        bankAccountService.delete(id);
        return Result.success();
    }
}
