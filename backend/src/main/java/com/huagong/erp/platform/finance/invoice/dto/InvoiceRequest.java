package com.huagong.erp.platform.finance.invoice.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InvoiceRequest(
        @NotBlank(message = "发票方向不能为空") String direction,
        @Size(max = 20) String invoiceType,
        @Size(max = 10) String currency,
        @DecimalMin(value = "0.000001", message = "汇率必须大于 0") BigDecimal exchangeRate,
        @Size(max = 50) String invoiceCode,
        @NotBlank(message = "发票号码不能为空") @Size(max = 50) String invoiceNo,
        @NotNull(message = "往来单位不能为空") Long partnerId,
        LocalDate invoiceDate,
        @NotNull(message = "价税合计不能为空")
        @DecimalMin(value = "0.0001", message = "价税合计必须大于 0")
        BigDecimal totalAmount,
        @DecimalMin(value = "0.0000", message = "税率不能为负")
        @DecimalMax(value = "1.0000", message = "税率不能超过 100%")
        BigDecimal taxRate,
        Long contractId,
        Long purchaseOrderId,
        Long companyId,
        @Size(max = 500) String remark
) {
}
