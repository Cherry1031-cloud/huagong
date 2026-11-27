package com.huagong.erp.platform.finance.invoice.dto;

import java.math.BigDecimal;

public record InvoiceReconSummary(
        int contractCount,
        BigDecimal contractAmount,
        BigDecimal invoicedAmount,
        BigDecimal receivedAmount,
        BigDecimal uninvoicedAmount,
        BigDecimal outstandingAmount,
        int unlinkedInvoiceCount,
        BigDecimal unlinkedInvoiceAmount
) {
}
