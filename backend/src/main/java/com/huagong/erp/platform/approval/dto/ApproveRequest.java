package com.huagong.erp.platform.approval.dto;

import jakarta.validation.constraints.Size;

public record ApproveRequest(
        @Size(max = 500) String comment
) {
}
