package com.huagong.erp.platform.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record ProfileUpdateRequest(
        @Size(max = 100) String realName,
        @Size(max = 100) String nickname,
        @Size(max = 32) String phone,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email
) {
}
