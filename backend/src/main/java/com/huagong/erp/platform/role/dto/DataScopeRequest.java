package com.huagong.erp.platform.role.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record DataScopeRequest(
        @NotBlank(message = "数据范围不能为空")
        @Pattern(regexp = "ALL|DEPT|DEPT_AND_CHILD|SELF|CUSTOM", message = "数据范围不合法")
        String dataScope,
        List<Long> deptIds
) {
}
