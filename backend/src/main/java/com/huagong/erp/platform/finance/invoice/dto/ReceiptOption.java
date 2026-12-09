package com.huagong.erp.platform.finance.invoice.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceiptOption(
        @JsonSerialize(using = ToStringSerializer.class) Long receiptId,
        LocalDate receiveDate,
        BigDecimal amount,
        BigDecimal allocatedAmount,
        BigDecimal availableAmount
) {
}
