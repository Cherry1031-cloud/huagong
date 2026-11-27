package com.huagong.erp.platform.dept.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.util.List;

public record DeptNode(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        String name,
        String code,
        String leader,
        String phone,
        Integer sort,
        Integer status,
        List<DeptNode> children
) {
}
