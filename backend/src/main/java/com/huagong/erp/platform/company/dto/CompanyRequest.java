package com.huagong.erp.platform.company.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompanyRequest(
        Long tenantId,
        @NotBlank(message = "公司编码不能为空") @Size(max = 50) String code,
        @NotBlank(message = "公司名称不能为空") @Size(max = 100) String name,
        Integer sort,
        Integer status,
        Boolean isDefault
) {
}
