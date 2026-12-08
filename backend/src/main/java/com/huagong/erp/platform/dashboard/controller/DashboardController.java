package com.huagong.erp.platform.dashboard.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.dashboard.dto.DashboardInsights;
import com.huagong.erp.platform.dashboard.dto.DashboardSummary;
import com.huagong.erp.platform.dashboard.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/summary")
    public Result<DashboardSummary> summary() {
        return Result.success(dashboardService.summary());
    }

    @GetMapping("/shipped-unreceived")
    public Result<java.util.List<com.huagong.erp.platform.dashboard.dto.ShippedUnreceivedItem>>
            shippedUnreceived() {
        return Result.success(dashboardService.shippedUnreceived());
    }

    @GetMapping("/company-summary")
    public Result<java.util.List<com.huagong.erp.platform.dashboard.dto.CompanySummary>>
            companySummary() {
        return Result.success(dashboardService.companySummary());
    }

    @GetMapping("/insights")
    public Result<DashboardInsights> insights() {
        return Result.success(dashboardService.insights());
    }
}
