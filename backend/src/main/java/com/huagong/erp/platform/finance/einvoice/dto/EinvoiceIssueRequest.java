package com.huagong.erp.platform.finance.einvoice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EinvoiceIssueRequest(
        @NotNull(message = "源发票不能为空") Long invoiceId,
        @NotBlank(message = "购方名称不能为空") @Size(max = 200) String buyerName,
        @Size(max = 64) String buyerTaxNo,
        @NotBlank(message = "销方名称不能为空") @Size(max = 200) String sellerName,
        @Size(max = 64) String sellerTaxNo,
        @Size(max = 500) String remark
) {
}
