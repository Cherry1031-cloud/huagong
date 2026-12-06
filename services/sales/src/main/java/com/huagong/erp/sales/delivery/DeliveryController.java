package com.huagong.erp.sales.delivery;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.sales.DocumentQuery;
import com.huagong.erp.sales.SalesDtos;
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
@RequestMapping("/api/v1/sales/deliveries")
public class DeliveryController {

    private final DeliveryService service;

    public DeliveryController(DeliveryService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<SalesDtos.DeliveryView>> page(@Valid DocumentQuery query) {
        return ApiResult.success(service.page(query));
    }

    @GetMapping("/{id}")
    public ApiResult<SalesDtos.DeliveryView> view(@PathVariable long id) {
        return ApiResult.success(service.view(id));
    }

    @PostMapping
    public ApiResult<String> create(@Valid @RequestBody SalesDtos.DeliveryRequest request) {
        return ApiResult.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody SalesDtos.DeliveryRequest request) {
        service.update(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResult.success();
    }

    @PostMapping("/{id}/confirm")
    public ApiResult<Void> confirm(@PathVariable long id) {
        service.confirm(id);
        return ApiResult.success();
    }
}
