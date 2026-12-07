package com.huagong.erp.identity.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class PermissionTemplateDtos {

    private PermissionTemplateDtos() {
    }

    public record ItemRequest(
            @NotBlank @Size(max = 20) String itemType,
            @NotBlank @Size(max = 100) String itemValue
    ) {
    }

    public record TemplateRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String name,
            @Size(max = 20) String scopeType,
            Integer status,
            @Size(max = 500) String remark,
            List<ItemRequest> items
    ) {
    }

    public record SettleRequest(
            @NotNull Long roleId
    ) {
    }

    public record ApplyResult(
            long roleId, String dataScope, int menuCount, int deptCount,
            int companyCount
    ) {
    }

    public record ItemView(String itemType, String itemValue) {
    }

    public record TemplateView(
            String id, String code, String name, String scopeType, int status,
            String remark, List<ItemView> items
    ) {
    }

    public record RoleTemplateView(
            String roleId, String templateId, String templateName, String appliedAt
    ) {
    }
}
