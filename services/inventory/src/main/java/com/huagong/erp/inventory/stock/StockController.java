package com.huagong.erp.inventory.stock;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryQuery;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class StockController {

    private final StockService service;

    public StockController(StockService service) {
        this.service = service;
    }

    @GetMapping("/stock-ins")
    public ApiResult<PageResult<InventoryDtos.StockInView>> pageIn(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.pageIn(query));
    }

    @GetMapping("/stock-ins/{id}")
    public ApiResult<InventoryDtos.StockInView> viewIn(@PathVariable long id) {
        return ApiResult.success(service.viewIn(id));
    }

    @PostMapping("/stock-ins")
    public ApiResult<String> createIn(
            @Valid @RequestBody InventoryDtos.StockInRequest request) {
        return ApiResult.success(String.valueOf(service.createIn(request)));
    }

    @PutMapping("/stock-ins/{id}")
    public ApiResult<Void> updateIn(
            @PathVariable long id, @Valid @RequestBody InventoryDtos.StockInRequest request) {
        service.updateIn(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/stock-ins/{id}")
    public ApiResult<Void> deleteIn(@PathVariable long id) {
        service.deleteIn(id);
        return ApiResult.success();
    }

    @PostMapping("/stock-ins/{id}/confirm")
    public ApiResult<Void> confirmIn(@PathVariable long id) {
        service.confirmIn(id);
        return ApiResult.success();
    }

    @GetMapping("/stock-outs")
    public ApiResult<PageResult<InventoryDtos.StockOutView>> pageOut(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.pageOut(query));
    }

    @GetMapping("/stock-outs/{id}")
    public ApiResult<InventoryDtos.StockOutView> viewOut(@PathVariable long id) {
        return ApiResult.success(service.viewOut(id));
    }

    @PostMapping("/stock-outs")
    public ApiResult<String> createOut(
            @Valid @RequestBody InventoryDtos.StockOutRequest request) {
        return ApiResult.success(String.valueOf(service.createOut(request)));
    }

    @PutMapping("/stock-outs/{id}")
    public ApiResult<Void> updateOut(
            @PathVariable long id, @Valid @RequestBody InventoryDtos.StockOutRequest request) {
        service.updateOut(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/stock-outs/{id}")
    public ApiResult<Void> deleteOut(@PathVariable long id) {
        service.deleteOut(id);
        return ApiResult.success();
    }

    @PostMapping("/stock-outs/{id}/confirm")
    public ApiResult<Void> confirmOut(@PathVariable long id) {
        service.confirmOut(id);
        return ApiResult.success();
    }
}
