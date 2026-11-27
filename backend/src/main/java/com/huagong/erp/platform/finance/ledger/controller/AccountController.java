package com.huagong.erp.platform.finance.ledger.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.ledger.dto.AccountQuery;
import com.huagong.erp.platform.finance.ledger.dto.AccountRequest;
import com.huagong.erp.platform.finance.ledger.dto.AccountView;
import com.huagong.erp.platform.finance.ledger.service.AccountService;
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
@RequestMapping("/api/v1/finance/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @GetMapping
    @RequiresPermission("fin:account:query")
    public Result<PageResult<AccountView>> page(@Valid AccountQuery query) {
        return Result.success(accountService.page(query));
    }

    @GetMapping("/options")
    @RequiresPermission("fin:account:query")
    public Result<List<AccountView>> options() {
        return Result.success(accountService.options());
    }

    @PostMapping
    @AuditLog(module = "account", action = "create")
    @RequiresPermission("fin:account:create")
    public Result<String> create(@Valid @RequestBody AccountRequest request) {
        return Result.success(String.valueOf(accountService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "account", action = "update")
    @RequiresPermission("fin:account:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AccountRequest request) {
        accountService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "account", action = "delete")
    @RequiresPermission("fin:account:delete")
    public Result<Void> delete(@PathVariable Long id) {
        accountService.delete(id);
        return Result.success();
    }
}
