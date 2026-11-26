package com.huagong.erp.platform.inventory.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WarehouseRequest(
        @NotBlank(message = "仓库编码不能为空") @Size(max = 50) String code,
        @NotBlank(message = "仓库名称不能为空") @Size(max = 100) String name,
        @Size(max = 255) String address,
        @Size(max = 64) String manager,
        @Size(max = 32) String phone,
        Integer status,
        @Size(max = 500) String remark
) {
}
