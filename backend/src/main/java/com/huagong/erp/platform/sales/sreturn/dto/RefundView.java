package com.huagong.erp.platform.sales.sreturn.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundView(
        Long id,
        String code,
        Long returnId,
        String returnCode,
        Long contractId,
        String contractCode,
        Long customerId,
        String customerName,
        BigDecimal amount,
        String status,
        LocalDateTime refundedAt,
        String remark,
        LocalDateTime createdAt
) {
}
