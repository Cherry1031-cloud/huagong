package com.huagong.erp.crm.customer;

import java.math.BigDecimal;

/**
 * Credit snapshot. Receivables live in finance-service, so used/overdue are
 * zero until that cross-service read is implemented.
 */
public record CreditView(
        String customerId,
        String customerName,
        BigDecimal creditLimit,
        BigDecimal usedAmount,
        BigDecimal availableAmount,
        BigDecimal overdueAmount,
        long unpaidCount
) {
}
