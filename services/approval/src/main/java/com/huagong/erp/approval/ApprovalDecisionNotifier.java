package com.huagong.erp.approval;

/** Notifies the monolith when an instance reaches a final decision. */
public interface ApprovalDecisionNotifier {

    /** @return true when the receiver acknowledged the callback. */
    boolean decision(String bizType, Long bizId, boolean approved, String comment, String payload);
}
