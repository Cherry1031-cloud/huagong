package com.huagong.erp.identity.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class RoleAdminDtos {

    private RoleAdminDtos() {
    }

    public record RoleRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 64) String name,
            @NotBlank @Pattern(regexp = "ALL|DEPT|DEPT_AND_CHILD|SELF|CUSTOM")
            String dataScope,
            Integer sort,
            Integer status,
            @Size(max = 255) String remark
    ) {
    }

    public record IdsRequest(@NotNull List<Long> ids) {
    }

    public record DataScopeRequest(
            @NotBlank @Pattern(regexp = "ALL|DEPT|DEPT_AND_CHILD|SELF|CUSTOM")
            String dataScope,
            List<Long> deptIds
    ) {
    }

    public record UserRolesRequest(@NotNull List<Long> roleIds) {
    }

    public record RoleRecord(
            String id, String code, String name, String dataScope,
            Integer sort, Integer status, String remark
    ) {
    }

    public record RoleView(
            String id, String code, String name, String dataScope,
            Integer sort, Integer status, String remark,
            List<String> menuIds, List<String> deptIds, List<String> companyIds
    ) {
    }

    public record RolePage(
            List<RoleRecord> records, long total, int current, int size
    ) {
    }

    public record MenuNode(
            String id, String parentId, String routeName, String title, String type,
            String path, String component, String redirect, String permission,
            String icon, Integer sort, Integer visible, Integer keepAlive,
            Integer constant, Integer status, List<MenuNode> children
    ) {
    }
}
