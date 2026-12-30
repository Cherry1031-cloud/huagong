package com.huagong.erp.platform.notification.service;

import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.approval.event.ApprovalFlowChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges approval flow transitions to notification rows + SSE push after the
 * approval transaction commits. Runs in its own REQUIRES_NEW transaction so a
 * failure rolls back cleanly without affecting the committed approval decision.
 */
@Component
@RequiredArgsConstructor
public class ApprovalNotificationListener {

    private final NotificationService notificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onFlowChanged(ApprovalFlowChangedEvent event) {
        Long previousTenant = TenantContext.get();
        try {
            TenantContext.set(event.tenantId());
            if ("PENDING".equals(event.outcome())) {
                notificationService.syncApprovalInstance(event.instanceId());
            } else {
                notificationService.finishApprovalNotifications(
                        event.instanceId(), event.outcome(), event.comment());
            }
        } finally {
            if (previousTenant == null) {
                TenantContext.clear();
            } else {
                TenantContext.set(previousTenant);
            }
        }
    }
}
