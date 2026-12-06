package com.huagong.erp.inventory.master;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
public class MasterDataController {

    private final MasterDataService service;

    public MasterDataController(MasterDataService service) {
        this.service = service;
    }

    @GetMapping("/products")
    public ApiResult<PageResult<InventoryDtos.ProductView>> products(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.products(query));
    }

    @PostMapping("/products")
    public ApiResult<String> createProduct(
            @Valid @RequestBody InventoryDtos.ProductRequest request) {
        return ApiResult.success(String.valueOf(service.createProduct(request)));
    }

    @PutMapping("/products/{id}")
    public ApiResult<Void> updateProduct(
            @PathVariable long id, @Valid @RequestBody InventoryDtos.ProductRequest request) {
        service.updateProduct(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/products/{id}")
    public ApiResult<Void> deleteProduct(@PathVariable long id) {
        service.deleteProduct(id);
        return ApiResult.success();
    }

    @GetMapping("/warehouses")
    public ApiResult<PageResult<InventoryDtos.WarehouseView>> warehouses(
            @Valid InventoryQuery query) {
        return ApiResult.success(service.warehouses(query));
    }

    @PostMapping("/warehouses")
    public ApiResult<String> createWarehouse(
            @Valid @RequestBody InventoryDtos.WarehouseRequest request) {
        return ApiResult.success(String.valueOf(service.createWarehouse(request)));
    }

    @PutMapping("/warehouses/{id}")
    public ApiResult<Void> updateWarehouse(
            @PathVariable long id, @Valid @RequestBody InventoryDtos.WarehouseRequest request) {
        service.updateWarehouse(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/warehouses/{id}")
    public ApiResult<Void> deleteWarehouse(@PathVariable long id) {
        service.deleteWarehouse(id);
        return ApiResult.success();
    }

    @GetMapping("/locations")
    public ApiResult<List<InventoryDtos.LocationView>> locations(
            @RequestParam long warehouseId) {
        return ApiResult.success(service.locations(warehouseId));
    }

    @PostMapping("/locations")
    public ApiResult<String> createLocation(
            @Valid @RequestBody InventoryDtos.LocationRequest request) {
        return ApiResult.success(String.valueOf(service.createLocation(request)));
    }

    @PutMapping("/locations/{id}")
    public ApiResult<Void> updateLocation(
            @PathVariable long id, @Valid @RequestBody InventoryDtos.LocationRequest request) {
        service.updateLocation(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/locations/{id}")
    public ApiResult<Void> deleteLocation(@PathVariable long id) {
        service.deleteLocation(id);
        return ApiResult.success();
    }
}
