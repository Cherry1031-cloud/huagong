package com.huagong.erp.platform.company.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

public record CompanyView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long tenantId,
        String code,
        String name,
        Integer sort,
        Integer status,
        boolean isDefault
) {
}
