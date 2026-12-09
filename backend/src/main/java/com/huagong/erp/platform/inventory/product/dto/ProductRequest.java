package com.huagong.erp.platform.inventory.product.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "产品名称不能为空") @Size(max = 200) String name,
        @Size(max = 100) String spec,
        @Size(max = 50) String category,
        @Size(max = 20) String unit,
        @Size(max = 100) String barcode,
        @Size(max = 20) String storageZone,
        Integer hazardFlag,
        @DecimalMin(value = "0.0000", message = "采购价不能为负") BigDecimal purchasePrice,
        @DecimalMin(value = "0.0000", message = "销售价不能为负") BigDecimal salePrice,
        @DecimalMin(value = "0.0000", message = "安全库存不能为负") BigDecimal safetyStock,
        Integer status,
        @Size(max = 500) String remark
) {
}
