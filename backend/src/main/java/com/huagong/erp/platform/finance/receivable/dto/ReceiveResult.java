package com.huagong.erp.platform.finance.receivable.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record ReceiveResult(
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approvalId
) {
}
