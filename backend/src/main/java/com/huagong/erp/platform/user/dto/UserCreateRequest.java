package com.huagong.erp.platform.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UserCreateRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "[A-Za-z0-9_]{3,64}", message = "用户名只能包含字母、数字、下划线，长度 3-64")
        String username,
        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度必须为 8-64")
        String password,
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
