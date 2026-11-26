package com.huagong.erp.platform.crm.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContactRequest(
        @NotBlank(message = "联系人姓名不能为空") @Size(max = 100) String name,
        @Size(max = 10) String gender,
        @Size(max = 100) String title,
        @Size(max = 50) String phone,
        @Size(max = 50) String mobile,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 100) String wechat,
        Integer isPrimary,
        @Size(max = 500) String remark
) {
}
