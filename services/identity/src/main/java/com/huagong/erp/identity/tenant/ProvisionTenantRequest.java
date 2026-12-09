package com.huagong.erp.identity.tenant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ProvisionTenantRequest(
        @NotBlank(message = "租户编码不能为空")
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,49}", message = "租户编码只能包含字母、数字、下划线和短横线")
        String code,
        @NotBlank(message = "租户名称不能为空")
        @Size(max = 100, message = "租户名称最长 100 个字符")
        String name,
        @NotBlank(message = "管理员账号不能为空")
        @Size(max = 64, message = "管理员账号最长 64 个字符")
        String adminUsername,
        @NotBlank(message = "管理员密码不能为空")
        String adminPassword,
        LocalDate expireAt,
        @Size(max = 500, message = "备注最长 500 个字符")
        String remark,
        @Pattern(regexp = "SCHEMA|DATABASE", message = "隔离模式只能是 SCHEMA 或 DATABASE")
        String isolationMode
) {
}
