package com.huagong.erp.platform.openapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApiKeyRequest(
        @NotBlank(message = "名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "权限范围不能为空") @Size(max = 500) String scopes,
        Integer status,
        @Size(max = 500) String remark
) {
}
