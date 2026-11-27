package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.tenant.dto.PaymentOrderView;
import com.huagong.erp.platform.tenant.service.TenantPaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class TenantPaymentController {

    private final TenantPaymentService paymentService;

    @PostMapping("/bills/{billId}/payment-order")
    public Result<PaymentOrderView> createOrder(@PathVariable Long billId) {
        return Result.success(paymentService.createForBill(billId));
    }
}
