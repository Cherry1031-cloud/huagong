package com.huagong.erp.platform.performance.kpi.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceMetricRequest;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceMetricView;
import com.huagong.erp.platform.performance.kpi.dto.PerformanceSummaryView;
import com.huagong.erp.platform.performance.kpi.service.PerformanceKpiService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/performance/kpi")
@RequiredArgsConstructor
public class PerformanceKpiController {

    private final PerformanceKpiService service;

    @GetMapping("/metrics")
    @RequiresPermission("hr:performance:query")
    public Result<List<PerformanceMetricView>> metrics() {
        return Result.success(service.metrics());
    }

    @PutMapping("/metrics/{id}")
    @RequiresPermission("hr:performance:update")
    public Result<Void> updateMetric(@PathVariable Long id,
                                     @Valid @RequestBody PerformanceMetricRequest request) {
        service.updateMetric(id, request);
        return Result.success();
    }

    @PostMapping("/generate")
    @RequiresPermission("hr:performance:generate")
    public Result<Integer> generate(@RequestParam String period) {
        return Result.success(service.generate(period));
    }

    @GetMapping("/summaries")
    @RequiresPermission("hr:performance:query")
    public Result<List<PerformanceSummaryView>> summaries(@RequestParam String period) {
        return Result.success(service.summaries(period));
    }

    @GetMapping("/summary/{employeeId}")
    @RequiresPermission("hr:performance:query")
    public Result<PerformanceSummaryView> summary(@PathVariable Long employeeId,
                                                  @RequestParam String period) {
        return Result.success(service.summary(employeeId, period));
    }
}
