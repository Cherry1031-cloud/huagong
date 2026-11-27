package com.huagong.erp.platform.tenant.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentCallbackRequest(
        @NotBlank(message = "orderNo 不能为空") String orderNo,
        @NotBlank(message = "tradeNo 不能为空") String tradeNo,
        @NotBlank(message = "amount 不能为空") String amount
) {
}
