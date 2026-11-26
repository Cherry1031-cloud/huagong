package com.huagong.erp.platform.approval.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record FlowView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String bizType,
        String name,
        BigDecimal minAmount,
        Integer enabled,
        String remark,
        LocalDateTime createdAt,
        List<FlowStepView> steps
) {
}
