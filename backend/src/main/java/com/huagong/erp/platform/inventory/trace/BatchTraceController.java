package com.huagong.erp.platform.inventory.trace;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/trace")
public class BatchTraceController {

    private final BatchTraceService service;

    public BatchTraceController(BatchTraceService service) {
        this.service = service;
    }

    @GetMapping("/batch")
    @RequiresPermission("inv:batch:query")
    public Result<BatchTraceService.TraceView> trace(
            @RequestParam String batchNo,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId) {
        return Result.success(service.trace(batchNo, productId, warehouseId));
    }

    @PostMapping("/batch/link")
    @RequiresPermission("inv:batch:link")
    public Result<Void> link(@Valid @RequestBody BatchLinkRequest request) {
        service.link(request);
        return Result.success();
    }
}
