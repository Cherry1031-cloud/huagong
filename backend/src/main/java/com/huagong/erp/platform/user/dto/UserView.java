package com.huagong.erp.platform.user.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;
import java.util.List;

public record UserView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String username,
        String realName,
        String nickname,
        String phone,
        String email,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        String deptName,
        @JsonSerialize(using = ToStringSerializer.class) Long postId,
        String postName,
        Integer status,
        List<RoleRef> roles,
        LocalDateTime createdAt
) {
    public record RoleRef(@JsonSerialize(using = ToStringSerializer.class) Long id, String code, String name) {
    }
}
