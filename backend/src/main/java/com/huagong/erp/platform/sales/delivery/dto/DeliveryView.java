package com.huagong.erp.platform.sales.delivery.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DeliveryView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        @JsonSerialize(using = ToStringSerializer.class) Long warehouseId,
        String warehouseName,
        LocalDate deliveryDate,
        String logisticsCompany,
        String trackingNo,
        LocalDateTime shippedAt,
        LocalDateTime receivedAt,
        String receiver,
        String logisticsStatus,
        String status,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        BigDecimal totalCost,
        String remark,
        String employeeName,
        String employeeNo,
        LocalDateTime createdAt,
        List<DeliveryItemView> items
) {
}
