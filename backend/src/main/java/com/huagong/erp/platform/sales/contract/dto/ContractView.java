package com.huagong.erp.platform.sales.contract.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ContractView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        String title,
        String type,
        String status,
        LocalDate signDate,
        LocalDate startDate,
        LocalDate endDate,
        @JsonSerialize(using = ToStringSerializer.class) Long ownerId,
        String ownerName,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String currency,
        BigDecimal exchangeRate,
        BigDecimal taxRate,
        BigDecimal amountExclTax,
        BigDecimal taxAmount,
        BigDecimal amountInclTax,
        BigDecimal discountAmount,
        BigDecimal freightAmount,
        BigDecimal totalAmount,
        BigDecimal baseTotalAmount,
        BigDecimal costAmount,
        BigDecimal deliveredCostAmount,
        BigDecimal grossProfit,
        BigDecimal actualGrossProfit,
        BigDecimal baseGrossProfit,
        String paymentTerms,
        String deliveryAddress,
        LocalDate deliveryDate,
        String remark,
        LocalDateTime createdAt,
        List<ContractItemView> items
) {
}
