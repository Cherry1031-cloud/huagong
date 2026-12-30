package com.huagong.erp.platform.finance.currency.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.currency.dto.CurrencyRequest;
import com.huagong.erp.platform.finance.currency.dto.CurrencyView;
import com.huagong.erp.platform.finance.currency.service.CurrencyService;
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
@RequestMapping("/api/v1/finance/currencies")
@RequiredArgsConstructor
public class CurrencyController {

    private final CurrencyService currencyService;

    @GetMapping
    @RequiresPermission("fin:currency:query")
    public Result<PageResult<CurrencyView>> page(@Valid PageParam query) {
        return Result.success(currencyService.page(query));
    }

    /** Currency dropdown options; login-only reference data used by contracts and invoices. */
    @GetMapping("/options")
    public Result<List<CurrencyView>> options() {
        return Result.success(currencyService.options());
    }

    @PostMapping
    @AuditLog(module = "currency", action = "create")
    @RequiresPermission("fin:currency:create")
    public Result<String> create(@Valid @RequestBody CurrencyRequest request) {
        return Result.success(String.valueOf(currencyService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "currency", action = "update")
    @RequiresPermission("fin:currency:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody CurrencyRequest request) {
        currencyService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "currency", action = "delete")
    @RequiresPermission("fin:currency:delete")
    public Result<Void> delete(@PathVariable Long id) {
        currencyService.delete(id);
        return Result.success();
    }
}
