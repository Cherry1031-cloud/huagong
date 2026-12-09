package com.huagong.erp.manufacturing;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/manufacturing")
public class ManufacturingController {

    private final ManufacturingService service;

    public ManufacturingController(ManufacturingService service) {
        this.service = service;
    }

    @GetMapping("/boms")
    public ApiResult<PageResult<ManufacturingDtos.BomView>> boms(
            @Valid ManufacturingQuery query) {
        return ApiResult.success(service.boms(query));
    }

    @GetMapping("/boms/{id}")
    public ApiResult<ManufacturingDtos.BomView> bom(@PathVariable long id) {
        return ApiResult.success(service.bom(id));
    }

    @GetMapping("/boms/{id}/exploded")
    public ApiResult<java.util.List<ManufacturingDtos.ExplodedItemView>> exploded(
            @PathVariable long id,
            @RequestParam(required = false) java.math.BigDecimal quantity) {
        return ApiResult.success(service.explodedBom(id, quantity));
    }

    @PostMapping("/boms")
    public ApiResult<String> createBom(
            @Valid @RequestBody ManufacturingDtos.BomRequest request) {
        return ApiResult.success(String.valueOf(service.createBom(request)));
    }

    @PutMapping("/boms/{id}")
    public ApiResult<Void> updateBom(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingDtos.BomRequest request) {
        service.updateBom(id, request);
        return ApiResult.success();
    }

    @PostMapping("/boms/{id}/activate")
    public ApiResult<Void> activateBom(@PathVariable long id) {
        service.activateBom(id);
        return ApiResult.success();
    }

    @PostMapping("/boms/{id}/deactivate")
    public ApiResult<Void> deactivateBom(@PathVariable long id) {
        service.deactivateBom(id);
        return ApiResult.success();
    }

    @GetMapping("/work-orders")
    public ApiResult<PageResult<ManufacturingDtos.WorkOrderView>> workOrders(
            @Valid ManufacturingQuery query) {
        return ApiResult.success(service.workOrders(query));
    }

    @GetMapping("/work-orders/{id}")
    public ApiResult<ManufacturingDtos.WorkOrderView> workOrder(@PathVariable long id) {
        return ApiResult.success(service.workOrder(id));
    }

    @PostMapping("/work-orders")
    public ApiResult<String> createWorkOrder(
            @Valid @RequestBody ManufacturingDtos.WorkOrderRequest request) {
        return ApiResult.success(String.valueOf(service.createWorkOrder(request)));
    }

    @PostMapping("/work-orders/{id}/release")
    public ApiResult<Void> releaseWorkOrder(@PathVariable long id) {
        service.releaseWorkOrder(id);
        return ApiResult.success();
    }

    @PostMapping("/work-orders/{id}/start")
    public ApiResult<Void> startWorkOrder(@PathVariable long id) {
        service.startWorkOrder(id);
        return ApiResult.success();
    }

    @PostMapping("/work-orders/{id}/issues")
    public ApiResult<Void> issueMaterial(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingDtos.IssueRequest request) {
        service.issueMaterial(id, request);
        return ApiResult.success();
    }

    @PostMapping("/work-orders/{id}/complete")
    public ApiResult<Void> completeWorkOrder(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingDtos.CompleteRequest request) {
        service.completeWorkOrder(id, request);
        return ApiResult.success();
    }

    @PostMapping("/work-orders/{id}/cancel")
    public ApiResult<Void> cancelWorkOrder(@PathVariable long id) {
        service.cancelWorkOrder(id);
        return ApiResult.success();
    }
}
