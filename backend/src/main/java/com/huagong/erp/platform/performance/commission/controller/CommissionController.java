package com.huagong.erp.platform.performance.commission.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.commission.dto.CommissionQuery;
import com.huagong.erp.platform.performance.commission.dto.CommissionView;
import com.huagong.erp.platform.performance.commission.service.CommissionService;
import com.huagong.erp.platform.export.service.ExportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/performance/commissions")
@RequiredArgsConstructor
public class CommissionController {

    private final CommissionService commissionService;
    private final ExportService exportService;

    @GetMapping("/export")
    @RequiresPermission("fin:commission:query")
    public void export(@Valid CommissionQuery query, HttpServletResponse response) throws IOException {
        exportService.exportCommissions(query, response);
    }

    @GetMapping
    @RequiresPermission("fin:commission:query")
    public Result<PageResult<CommissionView>> page(@Valid CommissionQuery query) {
        return Result.success(commissionService.page(query));
    }
}
