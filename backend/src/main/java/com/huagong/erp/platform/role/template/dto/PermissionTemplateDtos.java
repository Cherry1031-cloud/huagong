package com.huagong.erp.platform.role.template.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public class PermissionTemplateDtos {

    public record Item(String itemType, String itemValue) {
    }

    public record View(
            String id,
            String code,
            String name,
            String scopeType,
            Integer status,
            String remark,
            List<Item> items,
            String createdAt
    ) {
    }

    public record Payload(
            @NotBlank(message = "模板编码不能为空") String code,
            @NotBlank(message = "模板名称不能为空") String name,
            String scopeType,
            Integer status,
            String remark,
            List<Item> items
    ) {
    }

    public record ApplyRequest(String roleId) {
    }

    public record ApplyResult(String roleId, String dataScope, int menuCount, int deptCount, int companyCount) {
    }

    public record ChangeView(
            String id,
            String targetType,
            String targetId,
            String actorId,
            String action,
            String beforeJson,
            String afterJson,
            String ip,
            String ua,
            String createdAt
    ) {
    }
}
