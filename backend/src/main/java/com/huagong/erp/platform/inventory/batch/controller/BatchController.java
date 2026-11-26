package com.huagong.erp.platform.inventory.batch.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.batch.dto.BatchQuery;
import com.huagong.erp.platform.inventory.batch.dto.BatchView;
import com.huagong.erp.platform.inventory.batch.service.StockBatchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/batches")
@RequiredArgsConstructor
public class BatchController {

    private final StockBatchService batchService;

    @GetMapping
    @RequiresPermission("inv:batch:query")
    public Result<PageResult<BatchView>> page(@Valid BatchQuery query) {
        return Result.success(batchService.page(query));
    }
}
