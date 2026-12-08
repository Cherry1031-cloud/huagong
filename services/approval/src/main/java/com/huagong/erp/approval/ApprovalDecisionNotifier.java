package com.huagong.erp.approval;

/** Notifies the monolith when an instance reaches a final decision. */
public interface ApprovalDecisionNotifier {

    void decision(String bizType, Long bizId, boolean approved, String comment, String payload);
}
