package com.huagong.erp.platform.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserUpdateRequest(
        @Size(max = 64) String realName,
        @Size(max = 64) String nickname,
        @Size(max = 32) String phone,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        Long deptId,
        Long postId,
        Integer status,
        List<Long> roleIds,
        List<Long> companyIds
) {
}
