package com.huagong.erp.platform.menu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MenuRequest(
        Long parentId,
        @NotBlank(message = "路由名不能为空") @Size(max = 64) String routeName,
        @NotBlank(message = "标题不能为空") @Size(max = 64) String title,
        @NotBlank(message = "类型不能为空")
        @Pattern(regexp = "[MCF]", message = "菜单类型只能是 M/C/F")
        String type,
        @Size(max = 200) String path,
        @Size(max = 200) String component,
        @Size(max = 200) String redirect,
        @Size(max = 100) String permission,
        @Size(max = 100) String icon,
        Integer sort,
        Integer visible,
        Integer keepAlive,
        Integer constant,
        Integer status
) {
}
