package com.huagong.erp.platform.approval.event;

/**
 * Internal event for in-app notification fan-out after an approval flow transition commits.
 * outcome: PENDING (instance submitted or advanced to next step), APPROVED, REJECTED, CANCELLED.
 */
public record ApprovalFlowChangedEvent(
        Long instanceId,
        Long tenantId,
        String outcome,
        String comment
) {
}
