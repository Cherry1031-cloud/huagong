package com.huagong.erp.platform.dept.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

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
