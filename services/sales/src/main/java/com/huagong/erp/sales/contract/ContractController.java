package com.huagong.erp.sales.contract;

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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sales/contracts")
public class ContractController {

    private final ContractService service;

    public ContractController(ContractService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<PageResult<SalesDtos.ContractView>> page(@Valid DocumentQuery query) {
        return ApiResult.success(service.page(query));
    }

    @GetMapping("/{id}")
    public ApiResult<SalesDtos.ContractView> view(@PathVariable long id) {
        return ApiResult.success(service.view(id));
    }

    @PostMapping
    public ApiResult<String> create(
            @Valid @RequestBody SalesDtos.ContractRequest request,
            @RequestHeader(value = "X-Company-Id", required = false) Long companyId) {
        return ApiResult.success(String.valueOf(service.create(request, companyId)));
    }

    @PutMapping("/{id}")
    public ApiResult<Void> update(@PathVariable long id,
                                  @Valid @RequestBody SalesDtos.ContractRequest request) {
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

    @GetMapping("/{id}/payment-plans")
    public ApiResult<List<SalesDtos.PaymentPlanView>> paymentPlans(@PathVariable long id) {
        return ApiResult.success(service.paymentPlans(id));
    }

    @PostMapping("/{id}/payment-plans")
    public ApiResult<String> addPaymentPlan(
            @PathVariable long id,
            @Valid @RequestBody SalesDtos.PaymentPlanRequest request) {
        return ApiResult.success(String.valueOf(service.addPaymentPlan(id, request)));
    }

    @PutMapping("/{id}/payment-plans/{planId}")
    public ApiResult<Void> updatePaymentPlan(
            @PathVariable long id, @PathVariable long planId,
            @Valid @RequestBody SalesDtos.PaymentPlanRequest request) {
        service.updatePaymentPlan(id, planId, request);
        return ApiResult.success();
    }

    @DeleteMapping("/{id}/payment-plans/{planId}")
    public ApiResult<Void> deletePaymentPlan(@PathVariable long id,
                                             @PathVariable long planId) {
        service.deletePaymentPlan(id, planId);
        return ApiResult.success();
    }
}
