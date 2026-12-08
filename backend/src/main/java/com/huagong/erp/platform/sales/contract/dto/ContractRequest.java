package com.huagong.erp.platform.sales.contract.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ContractRequest(
        @NotNull(message = "客户不能为空") Long customerId,
        @NotBlank(message = "合同主题不能为空") @Size(max = 200) String title,
        @Size(max = 20) String type,
        LocalDate signDate,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 10) String currency,
        @DecimalMin(value = "0.000001", message = "汇率必须大于 0") BigDecimal exchangeRate,
        @DecimalMin(value = "0.0000", message = "税率不能为负")
        @DecimalMax(value = "1.0000", message = "税率不能超过 100%")
        BigDecimal taxRate,
        @DecimalMin(value = "0.0000", message = "优惠金额不能为负")
        BigDecimal discountAmount,
        @DecimalMin(value = "0.0000", message = "运费不能为负")
        BigDecimal freightAmount,
        @Size(max = 255) String paymentTerms,
        @Size(max = 255) String deliveryAddress,
        LocalDate deliveryDate,
        @Size(max = 1000) String remark,
        @Valid List<ContractItemRequest> items,
        Long companyId
) {
}
