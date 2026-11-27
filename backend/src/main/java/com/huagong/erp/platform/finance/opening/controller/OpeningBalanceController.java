package com.huagong.erp.platform.finance.opening.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceRequest;
import com.huagong.erp.platform.finance.opening.dto.OpeningBalanceView;
import com.huagong.erp.platform.finance.opening.service.OpeningBalanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/opening-balances")
@RequiredArgsConstructor
public class OpeningBalanceController {

    private final OpeningBalanceService openingBalanceService;

    @GetMapping
    @RequiresPermission("fin:opening:query")
    public Result<OpeningBalanceView> view(@RequestParam(required = false) Integer year) {
        return Result.success(openingBalanceService.view(year));
    }

    @PutMapping
    @AuditLog(module = "opening_balance", action = "save")
    @RequiresPermission("fin:opening:save")
    public Result<Void> save(@Valid @RequestBody OpeningBalanceRequest request) {
        openingBalanceService.save(request);
        return Result.success();
    }
}
