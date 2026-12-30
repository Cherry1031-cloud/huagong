package com.huagong.erp.platform.inventory.warehouse.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.warehouse.dto.WarehouseQuery;
import com.huagong.erp.platform.inventory.warehouse.dto.WarehouseRequest;
import com.huagong.erp.platform.inventory.warehouse.entity.InvWarehouse;
import com.huagong.erp.platform.inventory.warehouse.service.WarehouseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/warehouses")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;

    @GetMapping
    @RequiresPermission("inv:warehouse:query")
    public Result<PageResult<InvWarehouse>> page(@Valid WarehouseQuery query) {
        return Result.success(warehouseService.page(query));
    }

    /** Warehouse dropdown options; requires login only, not warehouse admin permission. */
    @GetMapping("/options")
    public Result<java.util.List<InvWarehouse>> options() {
        return Result.success(warehouseService.options());
    }

    @PostMapping
    @AuditLog(module = "warehouse", action = "create")
    @RequiresPermission("inv:warehouse:create")
    public Result<String> create(@Valid @RequestBody WarehouseRequest request) {
        return Result.success(String.valueOf(warehouseService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "warehouse", action = "update")
    @RequiresPermission("inv:warehouse:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody WarehouseRequest request) {
        warehouseService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "warehouse", action = "delete")
    @RequiresPermission("inv:warehouse:delete")
    public Result<Void> delete(@PathVariable Long id) {
        warehouseService.delete(id);
        return Result.success();
    }
}
