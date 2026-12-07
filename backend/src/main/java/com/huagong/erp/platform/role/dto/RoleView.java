package com.huagong.erp.platform.role.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.util.List;

public record RoleView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        String name,
        String dataScope,
        Integer sort,
        Integer status,
        String remark,
        @JsonSerialize(contentUsing = ToStringSerializer.class) List<Long> menuIds,
        @JsonSerialize(contentUsing = ToStringSerializer.class) List<Long> deptIds,
        @JsonSerialize(contentUsing = ToStringSerializer.class) List<Long> companyIds
) {
}
