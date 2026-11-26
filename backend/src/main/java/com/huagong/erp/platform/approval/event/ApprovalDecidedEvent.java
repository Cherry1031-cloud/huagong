package com.huagong.erp.platform.approval.event;

public record ApprovalDecidedEvent(
        String bizType,
        Long bizId,
        boolean approved,
        String comment,
        String payload
) {
}
