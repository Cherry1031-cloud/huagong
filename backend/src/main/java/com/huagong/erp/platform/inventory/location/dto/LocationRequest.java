package com.huagong.erp.platform.inventory.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LocationRequest(
        @NotNull(message = "仓库不能为空") Long warehouseId,
        @Size(max = 20) String temperatureZone,
        @Size(max = 20) String isolationType,
        @NotBlank(message = "库位编码不能为空") @Size(max = 50) String code,
        @NotBlank(message = "库位名称不能为空") @Size(max = 100) String name,
        Integer status,
        @Size(max = 500) String remark
) {
}
