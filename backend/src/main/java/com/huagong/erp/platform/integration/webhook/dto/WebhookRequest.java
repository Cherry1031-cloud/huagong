package com.huagong.erp.platform.integration.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WebhookRequest(
        @NotBlank(message = "名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "渠道不能为空") String channel,
        @NotBlank(message = "Webhook 地址不能为空") @Size(max = 500) String webhookUrl,
        @Size(max = 200) String secret,
        @Size(max = 500) String events,
        Integer enabled,
        @Size(max = 500) String remark
) {
}
