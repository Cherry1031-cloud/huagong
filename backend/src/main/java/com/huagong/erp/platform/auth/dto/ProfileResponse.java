package com.huagong.erp.platform.auth.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;
import java.util.List;

public record ProfileResponse(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String username,
        String realName,
        String nickname,
        String phone,
        String email,
        String deptName,
        String postName,
        List<RoleRef> roles,
        LocalDateTime createdAt
) {
    public record RoleRef(
            @JsonSerialize(using = ToStringSerializer.class) Long id,
            String code,
            String name
    ) {
    }
}
