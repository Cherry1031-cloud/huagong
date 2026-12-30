package com.huagong.erp.platform.finance.expense.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.expense.dto.ExpenseQuery;
import com.huagong.erp.platform.finance.expense.dto.ExpenseRequest;
import com.huagong.erp.platform.finance.expense.dto.ExpenseView;
import com.huagong.erp.platform.finance.expense.service.ExpenseService;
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
@RequestMapping("/api/v1/finance/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;

    @GetMapping
    @RequiresPermission("fin:expense:query")
    public Result<PageResult<ExpenseView>> page(@Valid ExpenseQuery query) {
        return Result.success(expenseService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("fin:expense:query")
    public Result<ExpenseView> view(@PathVariable Long id) {
        return Result.success(expenseService.view(id));
    }

    @PostMapping
    @AuditLog(module = "expense", action = "create")
    @RequiresPermission("fin:expense:create")
    public Result<String> create(@Valid @RequestBody ExpenseRequest request) {
        return Result.success(String.valueOf(expenseService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "expense", action = "update")
    @RequiresPermission("fin:expense:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        expenseService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "expense", action = "delete")
    @RequiresPermission("fin:expense:delete")
    public Result<Void> delete(@PathVariable Long id) {
        expenseService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    @AuditLog(module = "expense", action = "submit")
    @RequiresPermission("fin:expense:submit")
    public Result<Void> submit(@PathVariable Long id) {
        expenseService.submit(id);
        return Result.success();
    }

    @PostMapping("/{id}/withdraw")
    @AuditLog(module = "expense", action = "withdraw")
    @RequiresPermission("fin:expense:submit")
    public Result<Void> withdraw(@PathVariable Long id) {
        expenseService.withdraw(id);
        return Result.success();
    }

    @PostMapping("/{id}/pay")
    @AuditLog(module = "expense", action = "pay")
    @RequiresPermission("fin:expense:pay")
    public Result<Void> pay(@PathVariable Long id) {
        expenseService.pay(id);
        return Result.success();
    }
}
