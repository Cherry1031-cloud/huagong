package com.huagong.erp.platform.manufacturing;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/manufacturing")
@RequiredArgsConstructor
public class ManufacturingController {

    private final ManufacturingService service;

    @GetMapping("/boms")
    @RequiresPermission("mfg:bom:query")
    public Result<List<Map<String, Object>>> boms(@RequestParam(required = false) String keyword) {
        return Result.success(service.boms(keyword));
    }

    @GetMapping("/boms/{id}")
    @RequiresPermission("mfg:bom:query")
    public Result<Map<String, Object>> bom(@PathVariable long id) {
        return Result.success(service.bom(id));
    }

    @PostMapping("/boms")
    @RequiresPermission("mfg:bom:manage")
    public Result<String> createBom(@Valid @RequestBody ManufacturingDtos.BomRequest request) {
        return Result.success(String.valueOf(service.createBom(request)));
    }

    @PutMapping("/boms/{id}")
    @RequiresPermission("mfg:bom:manage")
    public Result<Void> updateBom(@PathVariable long id,
                                  @Valid @RequestBody ManufacturingDtos.BomRequest request) {
        service.updateBom(id, request);
        return Result.success();
    }

    @PostMapping("/boms/{id}/activate")
    @RequiresPermission("mfg:bom:manage")
    public Result<Void> activateBom(@PathVariable long id) {
        service.activateBom(id);
        return Result.success();
    }

    @GetMapping("/boms/{id}/exploded")
    @RequiresPermission("mfg:bom:query")
    public Result<List<Map<String, Object>>> exploded(@PathVariable long id,
                                                      @RequestParam(required = false) BigDecimal quantity) {
        return Result.success(service.explodedBom(id, quantity));
    }

    @GetMapping("/work-orders")
    @RequiresPermission("mfg:workorder:query")
    public Result<List<Map<String, Object>>> workOrders(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return Result.success(service.workOrders(keyword, status));
    }

    @GetMapping("/work-orders/{id}")
    @RequiresPermission("mfg:workorder:query")
    public Result<Map<String, Object>> workOrder(@PathVariable long id) {
        return Result.success(service.workOrder(id));
    }

    @PostMapping("/work-orders")
    @RequiresPermission("mfg:workorder:create")
    public Result<String> createWorkOrder(
            @Valid @RequestBody ManufacturingDtos.WorkOrderRequest request) {
        return Result.success(String.valueOf(service.createWorkOrder(request)));
    }

    @PostMapping("/work-orders/{id}/release")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> release(@PathVariable long id) {
        service.release(id);
        return Result.success();
    }

    @PostMapping("/work-orders/{id}/start")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> start(@PathVariable long id) {
        service.start(id);
        return Result.success();
    }

    @PostMapping("/work-orders/{id}/issues")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> issue(@PathVariable long id,
                              @Valid @RequestBody ManufacturingDtos.IssueRequest request) {
        service.issue(id, request);
        return Result.success();
    }

    @PostMapping("/work-orders/{id}/complete")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> complete(@PathVariable long id,
                                 @Valid @RequestBody ManufacturingDtos.CompleteRequest request) {
        service.complete(id, request);
        return Result.success();
    }

    @PostMapping("/work-orders/{id}/cancel")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> cancel(@PathVariable long id) {
        service.cancel(id);
        return Result.success();
    }

    @PutMapping("/work-orders/{id}/schedule")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> schedule(@PathVariable long id,
                                 @Valid @RequestBody ManufacturingDtos.ScheduleRequest request) {
        service.schedule(id, request);
        return Result.success();
    }

    @PutMapping("/work-orders/{id}/costs")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> costs(@PathVariable long id,
                              @Valid @RequestBody ManufacturingDtos.CostRequest request) {
        service.recordCosts(id, request);
        return Result.success();
    }

    @PostMapping("/work-orders/{id}/outsourcing")
    @RequiresPermission("mfg:workorder:update")
    public Result<String> outsourcing(@PathVariable long id,
                                      @Valid @RequestBody ManufacturingDtos.OutsourcingRequest request) {
        return Result.success(String.valueOf(service.createOutsourcing(id, request)));
    }

    @PutMapping("/outsourcing/{id}/status")
    @RequiresPermission("mfg:workorder:update")
    public Result<Void> outsourcingStatus(@PathVariable long id, @RequestParam String status) {
        service.setOutsourcingStatus(id, status);
        return Result.success();
    }

    @GetMapping("/routings")
    @RequiresPermission("mfg:bom:query")
    public Result<List<Map<String, Object>>> routings() {
        return Result.success(service.routings());
    }

    @PostMapping("/routings")
    @RequiresPermission("mfg:bom:manage")
    public Result<String> createRouting(@Valid @RequestBody ManufacturingDtos.RoutingRequest request) {
        return Result.success(String.valueOf(service.createRouting(request)));
    }
}
