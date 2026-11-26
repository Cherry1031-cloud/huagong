package com.huagong.erp.platform.sales.payment.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.sales.payment.dto.PaymentPlanRequest;
import com.huagong.erp.platform.sales.payment.dto.PaymentPlanView;
import com.huagong.erp.platform.sales.payment.dto.ReceiveRequest;
import com.huagong.erp.platform.sales.payment.service.PaymentPlanService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/sales")
@RequiredArgsConstructor
public class PaymentPlanController {

    private final PaymentPlanService paymentPlanService;

    @GetMapping("/contracts/{contractId}/payment-plans")
    @RequiresPermission("sal:payment:query")
    public Result<List<PaymentPlanView>> list(@PathVariable Long contractId) {
        return Result.success(paymentPlanService.listByContract(contractId));
    }

    @PostMapping("/contracts/{contractId}/payment-plans")
    @AuditLog(module = "payment-plan", action = "create")
    @RequiresPermission("sal:payment:create")
    public Result<String> create(@PathVariable Long contractId,
                                 @Valid @RequestBody PaymentPlanRequest request) {
        return Result.success(String.valueOf(paymentPlanService.create(contractId, request)));
    }

    @PutMapping("/payment-plans/{id}")
    @AuditLog(module = "payment-plan", action = "update")
    @RequiresPermission("sal:payment:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody PaymentPlanRequest request) {
        paymentPlanService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/payment-plans/{id}")
    @AuditLog(module = "payment-plan", action = "delete")
    @RequiresPermission("sal:payment:delete")
    public Result<Void> delete(@PathVariable Long id) {
        paymentPlanService.delete(id);
        return Result.success();
    }

    @PostMapping("/payment-plans/{id}/receive")
    @AuditLog(module = "payment-plan", action = "receive")
    @RequiresPermission("sal:payment:receive")
    public Result<Void> receive(@PathVariable Long id, @Valid @RequestBody ReceiveRequest request) {
        paymentPlanService.receive(id, request);
        return Result.success();
    }
}
