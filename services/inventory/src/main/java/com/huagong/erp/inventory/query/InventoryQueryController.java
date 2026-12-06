package com.huagong.erp.inventory.query;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryQuery;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryQueryController {

    private final InventoryQueryService service;

    public InventoryQueryController(InventoryQueryService service) {
        this.service = service;
    }

    @GetMapping("/stocks")
    public ApiResult<PageResult<InventoryDtos.InventoryView>> stocks(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.inventory(query));
    }

    @GetMapping("/transactions")
    public ApiResult<PageResult<InventoryDtos.TransactionView>> transactions(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.transactions(query));
    }

    @GetMapping("/batches")
    public ApiResult<PageResult<InventoryDtos.BatchView>> batches(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.batches(query));
    }
}
