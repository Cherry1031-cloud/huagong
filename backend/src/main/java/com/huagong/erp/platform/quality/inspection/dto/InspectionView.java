package com.huagong.erp.platform.quality.inspection.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record InspectionView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long companyId,
        String code,
        String inspectionType,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        String productName,
        String batchNo,
        @JsonSerialize(using = ToStringSerializer.class) Long supplierId,
        @JsonSerialize(using = ToStringSerializer.class) Long purchaseOrderId,
        BigDecimal quantity,
        BigDecimal sampleSize,
        BigDecimal aql,
        BigDecimal acceptanceNumber,
        String status,
        @JsonSerialize(using = ToStringSerializer.class) Long inspectorId,
        String inspectorName,
        LocalDateTime inspectedAt,
        String conclusion,
        String remark,
        LocalDateTime createdAt
) {
}
