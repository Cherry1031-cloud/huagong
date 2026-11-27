package com.huagong.erp.platform.finance.invoice.dto;

import java.util.List;

public record InvoiceReconView(List<InvoiceReconRow> rows, InvoiceReconSummary summary) {
}
