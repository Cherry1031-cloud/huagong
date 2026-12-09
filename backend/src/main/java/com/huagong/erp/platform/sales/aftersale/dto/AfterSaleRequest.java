package com.huagong.erp.platform.sales.aftersale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record AfterSaleRequest(
        @NotBlank(message = "售后单号不能为空") @Size(max = 50) String ticketNo,
        Long customerId,
        Long contractId,
        @Size(max = 20) String type,
        @Size(max = 20) String status,
        @Size(max = 1000) String description,
        @Size(max = 1000) String resolution,
        Long companyId,
        BigDecimal laborHours,
        BigDecimal laborRate,
        BigDecimal partsCost,
        BigDecimal otherCost,
        List<AfterSaleItemRequest> items
) {
}
