package com.huagong.erp.platform.user.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * Minimal user dropdown projection for assignee/owner filters (excludes password, phone, email, roles).
 */
public record UserOption(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String username,
        String realName,
        @JsonSerialize(using = ToStringSerializer.class) Long deptId,
        Integer status
) {
}
