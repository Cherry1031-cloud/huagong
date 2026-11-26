package com.huagong.erp.platform.post.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PostRequest(
        @NotBlank(message = "岗位编码不能为空") @Size(max = 64) String code,
        @NotBlank(message = "岗位名称不能为空") @Size(max = 64) String name,
        Integer sort,
        Integer status
) {
}
