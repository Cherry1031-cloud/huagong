package com.huagong.erp.platform.quality.inspection.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record InspectionRequest(
        @Size(max = 50) String code,
        @NotBlank(message = "检验类型不能为空") @Size(max = 20) String inspectionType,
        Long productId,
        @NotBlank(message = "产品名称不能为空") @Size(max = 200) String productName,
        @Size(max = 50) String batchNo,
        Long supplierId,
        Long purchaseOrderId,
        @NotNull(message = "检验数量不能为空") BigDecimal quantity,
        BigDecimal sampleSize,
        BigDecimal aql,
        @Size(max = 20) String status,
        @Size(max = 500) String conclusion,
        @Size(max = 500) String remark,
        Long companyId
) {
}
