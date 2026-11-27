package com.huagong.erp.platform.sales.channel.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ChannelOrderView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String channel,
        String externalNo,
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String customerName,
        LocalDate orderDate,
        BigDecimal totalAmount,
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long contractId,
        String contractCode,
        String remark,
        LocalDateTime createdAt,
        List<ChannelOrderItemView> items
) {
}
