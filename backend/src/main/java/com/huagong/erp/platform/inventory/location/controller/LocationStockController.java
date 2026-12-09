package com.huagong.erp.platform.inventory.location.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.location.dto.LocationMoveRequest;
import com.huagong.erp.platform.inventory.location.service.LocationStockService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory/location-stock")
public class LocationStockController {

    private final LocationStockService service;

    public LocationStockController(LocationStockService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission("inv:location:query")
    public Result<List<LocationStockService.LocationStockRow>> stock(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long locationId) {
        return Result.success(service.stock(warehouseId, locationId));
    }

    @PostMapping("/upbin")
    @RequiresPermission("inv:location:move")
    public Result<Void> upbin(@Valid @RequestBody LocationMoveRequest request) {
        service.upbin(request);
        return Result.success();
    }

    @PostMapping("/pick")
    @RequiresPermission("inv:location:move")
    public Result<Void> pick(@Valid @RequestBody LocationMoveRequest request) {
        service.pick(request);
        return Result.success();
    }

    @PostMapping("/move")
    @RequiresPermission("inv:location:move")
    public Result<Void> move(@Valid @RequestBody LocationMoveRequest request) {
        service.move(request);
        return Result.success();
    }
}
