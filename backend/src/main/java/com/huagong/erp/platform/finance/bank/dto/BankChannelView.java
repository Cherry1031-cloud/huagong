package com.huagong.erp.platform.finance.bank.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
