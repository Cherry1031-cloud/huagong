package com.huagong.erp.manufacturing;

import com.huagong.erp.common.api.ApiResult;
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
@RequestMapping("/api/v1/manufacturing")
public class ManufacturingExtensionController {

    private final ManufacturingExtensionService service;

    public ManufacturingExtensionController(ManufacturingExtensionService service) {
        this.service = service;
    }

    @GetMapping("/routings")
    public ApiResult<List<ManufacturingExtensionDtos.RoutingView>> routings(
            @RequestParam(required = false) String keyword) {
        return ApiResult.success(service.routings(keyword));
    }

    @PostMapping("/routings")
    public ApiResult<String> createRouting(
            @Valid @RequestBody ManufacturingExtensionDtos.RoutingRequest request) {
        return ApiResult.success(String.valueOf(service.createRouting(request)));
    }

    @PutMapping("/routings/{id}")
    public ApiResult<Void> updateRouting(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingExtensionDtos.RoutingRequest request) {
        service.updateRouting(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/routings/{id}")
    public ApiResult<Void> deleteRouting(@PathVariable long id) {
        service.deleteRouting(id);
        return ApiResult.success();
    }

    @PutMapping("/work-orders/{id}/schedule")
    public ApiResult<Void> schedule(@PathVariable long id,
                                    @Valid @RequestBody ManufacturingExtensionDtos.ScheduleRequest request) {
        service.schedule(id, request);
        return ApiResult.success();
    }

    @GetMapping("/work-orders/{id}/outsourcing")
    public ApiResult<List<ManufacturingExtensionDtos.OutsourcingView>> outsourcing(
            @PathVariable long id) {
        return ApiResult.success(service.outsourcing(id));
    }

    @PostMapping("/work-orders/{id}/outsourcing")
    public ApiResult<String> createOutsourcing(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingExtensionDtos.OutsourcingRequest request) {
        return ApiResult.success(String.valueOf(service.createOutsourcing(id, request)));
    }

    @PutMapping("/outsourcing/{id}/status")
    public ApiResult<Void> setOutsourcingStatus(@PathVariable long id,
                                                @RequestParam String status) {
        service.setOutsourcingStatus(id, status);
        return ApiResult.success();
    }

    @PutMapping("/work-orders/{id}/costs")
    public ApiResult<Void> recordCosts(@PathVariable long id,
                                       @Valid @RequestBody ManufacturingExtensionDtos.CostRequest request) {
        service.recordCosts(id, request);
        return ApiResult.success();
    }

    @PostMapping("/work-orders/{id}/batch-link")
    public ApiResult<Void> linkBatch(
            @PathVariable long id,
            @Valid @RequestBody ManufacturingExtensionDtos.BatchLinkRequest request) {
        service.linkBatch(id, request);
        return ApiResult.success();
    }
}
