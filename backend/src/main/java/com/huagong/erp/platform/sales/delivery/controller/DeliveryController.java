package com.huagong.erp.platform.sales.delivery.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryQuery;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryReceiveRequest;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryShipRequest;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryRequest;
import com.huagong.erp.platform.sales.delivery.dto.DeliveryView;
import com.huagong.erp.platform.sales.delivery.service.DeliveryService;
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
@RequestMapping("/api/v1/sales/deliveries")
@RequiredArgsConstructor
public class DeliveryController {

    private final DeliveryService deliveryService;

    @GetMapping
    @RequiresPermission("sal:delivery:query")
    public Result<PageResult<DeliveryView>> page(@Valid DeliveryQuery query) {
        return Result.success(deliveryService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresPermission("sal:delivery:query")
    public Result<DeliveryView> view(@PathVariable Long id) {
        return Result.success(deliveryService.view(id));
    }

    @PostMapping
    @AuditLog(module = "sales_delivery", action = "create")
    @RequiresPermission("sal:delivery:create")
    public Result<String> create(@Valid @RequestBody DeliveryRequest request) {
        return Result.success(String.valueOf(deliveryService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "sales_delivery", action = "update")
    @RequiresPermission("sal:delivery:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody DeliveryRequest request) {
        deliveryService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "sales_delivery", action = "delete")
    @RequiresPermission("sal:delivery:delete")
    public Result<Void> delete(@PathVariable Long id) {
        deliveryService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/ship")
    @AuditLog(module = "sales_delivery", action = "ship")
    @RequiresPermission("sal:delivery:update")
    public Result<Void> ship(@PathVariable Long id,
                             @Valid @RequestBody DeliveryShipRequest request) {
        deliveryService.ship(id, request.logisticsCompany(), request.trackingNo());
        return Result.success();
    }

    @PostMapping("/{id}/receive")
    @AuditLog(module = "sales_delivery", action = "receive")
    @RequiresPermission("sal:delivery:update")
    public Result<Void> receive(@PathVariable Long id,
                                @Valid @RequestBody DeliveryReceiveRequest request) {
        deliveryService.receive(id, request.receiver());
        return Result.success();
    }

    @PostMapping("/{id}/confirm")
    @AuditLog(module = "sales_delivery", action = "confirm")
    @RequiresPermission("sal:delivery:confirm")
    public Result<Void> confirm(@PathVariable Long id) {
        deliveryService.confirm(id);
        return Result.success();
    }
}
