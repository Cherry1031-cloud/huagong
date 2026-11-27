package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.PageParam;
import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.tenant.dto.PaymentOrderView;
import com.huagong.erp.platform.tenant.dto.TenantBillView;
import com.huagong.erp.platform.tenant.service.TenantBillingService;
import com.huagong.erp.platform.tenant.service.TenantPaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/billing")
@RequiredArgsConstructor
public class TenantPaymentController {

    private final TenantPaymentService paymentService;
    private final TenantBillingService billingService;

    @GetMapping("/my/bills")
    @RequiresPermission("billing:self:query")
    public Result<PageResult<TenantBillView>> myBills(@Valid PageParam query) {
        return Result.success(billingService.myBills(query));
    }

    @PostMapping("/bills/{billId}/payment-order")
    public Result<PaymentOrderView> createOrder(@PathVariable Long billId) {
        return Result.success(paymentService.createForBill(billId));
    }
}
