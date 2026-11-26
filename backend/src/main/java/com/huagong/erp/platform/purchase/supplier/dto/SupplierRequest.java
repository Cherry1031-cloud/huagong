package com.huagong.erp.platform.purchase.supplier.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank(message = "供应商名称不能为空") @Size(max = 200) String name,
        @Size(max = 50) String contact,
        @Size(max = 50) String phone,
        @Size(max = 100) String email,
        @Size(max = 500) String address,
        Integer status,
        @Size(max = 500) String remark
) {
}
