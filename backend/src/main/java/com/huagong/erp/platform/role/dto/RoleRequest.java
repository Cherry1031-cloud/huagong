package com.huagong.erp.platform.role.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RoleRequest(
        @NotBlank(message = "角色编码不能为空") @Size(max = 64) String code,
        @NotBlank(message = "角色名称不能为空") @Size(max = 64) String name,
        @NotBlank(message = "数据范围不能为空")
        @Pattern(regexp = "ALL|DEPT|DEPT_AND_CHILD|SELF|CUSTOM", message = "数据范围不合法")
        String dataScope,
        Integer sort,
        Integer status,
        @Size(max = 255) String remark
) {
}
