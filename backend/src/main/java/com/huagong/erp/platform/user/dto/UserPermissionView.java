package com.huagong.erp.platform.user.dto;

import java.util.List;

public record UserPermissionView(List<String> effective, List<String> grants, List<String> denies) {
}
