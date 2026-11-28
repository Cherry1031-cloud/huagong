package com.huagong.erp.platform.inventory.location.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.inventory.location.dto.LocationRequest;
import com.huagong.erp.platform.inventory.location.dto.LocationView;
import com.huagong.erp.platform.inventory.location.service.LocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventory/locations")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping
    @RequiresPermission("inv:location:query")
    public Result<PageResult<LocationView>> page(@Valid PageParam query,
                                                 @RequestParam(required = false) Long warehouseId) {
        return Result.success(locationService.page(query, warehouseId));
    }

    @PostMapping
    @AuditLog(module = "location", action = "create")
    @RequiresPermission("inv:location:create")
    public Result<String> create(@Valid @RequestBody LocationRequest request) {
        return Result.success(String.valueOf(locationService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "location", action = "update")
    @RequiresPermission("inv:location:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody LocationRequest request) {
        locationService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "location", action = "delete")
    @RequiresPermission("inv:location:delete")
    public Result<Void> delete(@PathVariable Long id) {
        locationService.delete(id);
        return Result.success();
    }
}
