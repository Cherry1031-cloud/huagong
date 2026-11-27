package com.huagong.erp.platform.finance.bank.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

public record BankChannelView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        @JsonSerialize(using = ToStringSerializer.class) Long bankAccountId,
        String bankAccountName,
        String provider,
        String apiUrl,
        String appKey,
        boolean hasSecret,
        Integer enabled,
        LocalDateTime lastSyncAt,
        String remark,
        LocalDateTime createdAt
) {
}
