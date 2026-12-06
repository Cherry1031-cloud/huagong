package com.huagong.erp.inventory.movement;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.inventory.InventoryDtos;
import com.huagong.erp.inventory.InventoryQuery;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory")
public class MovementController {

    private final MovementService service;

    public MovementController(MovementService service) {
        this.service = service;
    }

    @GetMapping("/transfers")
    public ApiResult<PageResult<InventoryDtos.TransferView>> transfers(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.pageTransfers(query));
    }

    @GetMapping("/transfers/{id}")
    public ApiResult<InventoryDtos.TransferView> transfer(@PathVariable long id) {
        return ApiResult.success(service.viewTransfer(id));
    }

    @PostMapping("/transfers")
    public ApiResult<String> createTransfer(
            @Valid @RequestBody InventoryDtos.TransferRequest request) {
        return ApiResult.success(String.valueOf(service.createTransfer(request)));
    }

    @PostMapping("/transfers/{id}/confirm")
    public ApiResult<Void> confirmTransfer(@PathVariable long id) {
        service.confirmTransfer(id);
        return ApiResult.success();
    }

    @GetMapping("/stocktakes")
    public ApiResult<PageResult<InventoryDtos.StocktakeView>> stocktakes(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.pageStocktakes(query));
    }

    @GetMapping("/stocktakes/{id}")
    public ApiResult<InventoryDtos.StocktakeView> stocktake(@PathVariable long id) {
        return ApiResult.success(service.viewStocktake(id));
    }

    @PostMapping("/stocktakes")
    public ApiResult<String> createStocktake(
            @Valid @RequestBody InventoryDtos.StocktakeRequest request) {
        return ApiResult.success(String.valueOf(service.createStocktake(request)));
    }

    @PostMapping("/stocktakes/{id}/confirm")
    public ApiResult<Void> confirmStocktake(@PathVariable long id) {
        service.confirmStocktake(id);
        return ApiResult.success();
    }
}
