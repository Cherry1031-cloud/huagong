package com.huagong.erp.platform.user.dto;

import java.util.List;

public record UserPermissionRequest(List<String> grants, List<String> denies) {
}
