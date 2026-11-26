package com.huagong.erp.platform.finance.payable.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record PaymentResult(
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long approvalId
) {
}
