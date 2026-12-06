package com.huagong.erp.sales.price;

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
@RequestMapping("/api/v1/sales/price-policies")
public class PricePolicyController {

    private final PricePolicyService service;

    public PricePolicyController(PricePolicyService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<SalesDtos.PricePolicyView>> page(@Valid DocumentQuery query) {
        return ApiResult.success(service.page(query));
    }

    @PostMapping
    public ApiResult<String> create(
            @Valid @RequestBody SalesDtos.PricePolicyRequest request) {
        return ApiResult.success(String.valueOf(service.create(request)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody SalesDtos.PricePolicyRequest request) {
        service.update(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}")
    public ApiResult<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResult.success();
    }
}
