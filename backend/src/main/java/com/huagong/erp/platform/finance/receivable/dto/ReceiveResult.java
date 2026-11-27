package com.huagong.erp.platform.finance.receivable.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

public record ReceiveResult(
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approvalId
) {
}
