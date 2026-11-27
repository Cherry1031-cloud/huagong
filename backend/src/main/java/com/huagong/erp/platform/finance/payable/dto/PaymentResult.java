package com.huagong.erp.platform.finance.payable.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

public record PaymentResult(
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approvalId
) {
}
