package com.huagong.erp.platform.tenant.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;

public record DunningReceiptRequest(
        @NotBlank(message = "messageId 不能为空") String messageId,
        @NotBlank(message = "status 不能为空") String status,
        LocalDateTime deliveredAt
) {
}
