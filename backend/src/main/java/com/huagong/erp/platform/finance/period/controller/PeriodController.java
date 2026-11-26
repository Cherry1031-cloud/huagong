package com.huagong.erp.platform.finance.period.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.finance.period.dto.PeriodView;
import com.huagong.erp.platform.finance.period.service.PeriodService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance/periods")
@RequiredArgsConstructor
public class PeriodController {

    private final PeriodService periodService;

    @GetMapping
    @RequiresPermission("fin:period:query")
    public Result<PageResult<PeriodView>> page(@Valid PageParam query) {
        return Result.success(periodService.page(query));
    }

    @PostMapping("/{period}/close")
    @AuditLog(module = "period", action = "close")
    @RequiresPermission("fin:period:close")
    public Result<PeriodView> close(@PathVariable String period) {
        return Result.success(periodService.close(period));
    }

    @PostMapping("/{period}/reopen")
    @AuditLog(module = "period", action = "reopen")
    @RequiresPermission("fin:period:reopen")
    public Result<Void> reopen(@PathVariable String period) {
        periodService.reopen(period);
        return Result.success();
    }
}
