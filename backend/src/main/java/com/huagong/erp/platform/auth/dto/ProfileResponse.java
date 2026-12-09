package com.huagong.erp.platform.auth.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;
import java.util.List;

public record ProfileResponse(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String username,
        String realName,
        String nickname,
        String phone,
        String email,
        String avatar,
        String deptName,
        String postName,
        List<RoleRef> roles,
        List<String> permissions,
        LocalDateTime createdAt
) {
    public record RoleRef(
            @JsonSerialize(using = ToStringSerializer.class) Long id,
            String code,
            String name
    ) {
    }
}
