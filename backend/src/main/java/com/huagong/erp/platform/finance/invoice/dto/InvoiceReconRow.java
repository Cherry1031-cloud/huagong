package com.huagong.erp.platform.finance.invoice.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;

/**
 * Contract-level invoice/receivable reconciliation. Amounts are in base currency.
 */
public record InvoiceReconRow(
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        String contractTitle,
        String customerName,
        BigDecimal contractAmount,
        BigDecimal invoicedAmount,
        BigDecimal uninvoicedAmount,
        BigDecimal receivedAmount,
        BigDecimal outstandingAmount,
        BigDecimal invoiceOutstandingAmount,
        int invoiceCount,
        String status
) {
}
