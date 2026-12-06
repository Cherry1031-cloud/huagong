package com.huagong.erp.purchase;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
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

@RestController
@RequestMapping("/api/v1/purchase")
public class PurchaseController {

    private final PurchaseService service;

    public PurchaseController(PurchaseService service) {
        this.service = service;
    }

    @GetMapping("/suppliers")
    public ApiResult<PageResult<PurchaseDtos.SupplierView>> suppliers(
            @Valid PurchaseQuery query) {
        return ApiResult.success(service.suppliers(query));
    }

    @PostMapping("/suppliers")
    public ApiResult<String> createSupplier(
            @Valid @RequestBody PurchaseDtos.SupplierRequest request) {
        return ApiResult.success(String.valueOf(service.createSupplier(request)));
    }

    @PutMapping("/suppliers/{id}")
    public ApiResult<Void> updateSupplier(
            @PathVariable long id, @Valid @RequestBody PurchaseDtos.SupplierRequest request) {
        service.updateSupplier(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/suppliers/{id}")
    public ApiResult<Void> deleteSupplier(@PathVariable long id) {
        service.deleteSupplier(id);
        return ApiResult.success();
    }

    @GetMapping("/orders")
    public ApiResult<PageResult<PurchaseDtos.OrderView>> orders(
            @Valid PurchaseQuery query) {
        return ApiResult.success(service.orders(query));
    }

    @GetMapping("/orders/{id}")
    public ApiResult<PurchaseDtos.OrderView> order(@PathVariable long id) {
        return ApiResult.success(service.viewOrder(id));
    }

    @PostMapping("/orders")
    public ApiResult<String> createOrder(
            @Valid @RequestBody PurchaseDtos.OrderRequest request,
            @RequestHeader(value = "X-Company-Id", required = false) Long companyId) {
        return ApiResult.success(String.valueOf(service.createOrder(request, companyId)));
    }

    @PutMapping("/orders/{id}")
    public ApiResult<Void> updateOrder(
            @PathVariable long id, @Valid @RequestBody PurchaseDtos.OrderRequest request) {
        service.updateOrder(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/orders/{id}")
    public ApiResult<Void> deleteOrder(@PathVariable long id) {
        service.deleteOrder(id);
        return ApiResult.success();
    }

    @PostMapping("/orders/{id}/confirm")
    public ApiResult<Void> confirmOrder(@PathVariable long id) {
        service.confirmOrder(id);
        return ApiResult.success();
    }

    @PostMapping("/orders/{id}/receive")
    public ApiResult<Void> receive(
            @PathVariable long id, @Valid @RequestBody PurchaseDtos.ReceiveRequest request) {
        service.receive(id, request);
        return ApiResult.success();
    }

    @GetMapping("/returns")
    public ApiResult<PageResult<PurchaseDtos.ReturnView>> returns(
            @Valid PurchaseQuery query) {
        return ApiResult.success(service.returns(query));
    }

    @GetMapping("/returns/{id}")
    public ApiResult<PurchaseDtos.ReturnView> purchaseReturn(@PathVariable long id) {
        return ApiResult.success(service.viewReturn(id));
    }

    @PostMapping("/returns")
    public ApiResult<String> createReturn(
            @Valid @RequestBody PurchaseDtos.ReturnRequest request) {
        return ApiResult.success(String.valueOf(service.createReturn(request)));
    }

    @PostMapping("/returns/{id}/confirm")
    public ApiResult<Void> confirmReturn(@PathVariable long id) {
        service.confirmReturn(id);
        return ApiResult.success();
    }
}
