package com.huagong.erp.platform.dept.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DeptRequest(
        @NotNull(message = "parentId 不能为空") Long parentId,
        @NotBlank(message = "部门名称不能为空") @Size(max = 64) String name,
        @NotBlank(message = "部门编码不能为空") @Size(max = 64) String code,
        @Size(max = 64) String leader,
        @Size(max = 32) String phone,
        Integer sort,
        Integer status
) {
}
