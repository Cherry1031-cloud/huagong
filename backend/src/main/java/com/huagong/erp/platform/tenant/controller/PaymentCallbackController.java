package com.huagong.erp.platform.tenant.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.tenant.dto.PaymentCallbackRequest;
import com.huagong.erp.platform.tenant.service.TenantPaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/payment")
@RequiredArgsConstructor
public class PaymentCallbackController {

    private final TenantPaymentService paymentService;

    @PostMapping("/callback/{channel}")
    public Result<Void> callback(
            @PathVariable String channel,
            @Valid @RequestBody PaymentCallbackRequest request,
            @RequestHeader(value = "X-Payment-Signature", required = false) String signature)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        paymentService.handleCallback(channel, request.orderNo(), request.tradeNo(),
                request.amount(), signature,
                new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(request));
        return Result.success();
    }
}
