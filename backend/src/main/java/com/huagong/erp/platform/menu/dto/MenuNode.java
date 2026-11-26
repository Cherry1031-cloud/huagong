package com.huagong.erp.platform.menu.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.util.List;

public record MenuNode(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        String routeName,
        String title,
        String type,
        String path,
        String component,
        String redirect,
        String permission,
        String icon,
        Integer sort,
        Integer visible,
        Integer keepAlive,
        Integer constant,
        Integer status,
        List<MenuNode> children
) {
}
