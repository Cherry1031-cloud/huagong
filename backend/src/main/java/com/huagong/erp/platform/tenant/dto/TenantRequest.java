package com.huagong.erp.platform.tenant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TenantRequest(
        @NotBlank(message = "租户编码不能为空")
        @Pattern(regexp = "^[a-z0-9_-]{2,50}$", message = "租户编码只能包含小写字母、数字、下划线或中划线")
        String code,
        @NotBlank(message = "租户名称不能为空") @Size(max = 100) String name,
        @Size(max = 20) String plan,
        Integer maxUsers,
        @Size(max = 500) String logoUrl,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "主题色必须为 #RRGGBB")
        String themeColor,
        @Size(max = 200) String domain,
        @jakarta.validation.constraints.Email(message = "账单邮箱格式不正确") @Size(max = 128) String billingEmail,
        @Size(max = 32) String billingPhone,
        Boolean autoRenew,
        Boolean autoCharge,
        @Size(max = 128) String paymentCustomerId,
        Boolean requireMfa,
        Integer status,
        LocalDate expireAt,
        @Size(max = 64) String adminUsername,
        @Size(min = 6, max = 64, message = "管理员密码至少 6 位") String adminPassword,
        @Size(max = 500) String remark
) {
}
