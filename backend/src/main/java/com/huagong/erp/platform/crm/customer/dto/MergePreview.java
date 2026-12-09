package com.huagong.erp.platform.crm.customer.dto;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * What will move when a source customer is merged into a target customer.
 */
public record MergePreview(
        @JsonSerialize(using = ToStringSerializer.class) Long sourceId,
        String sourceName,
        @JsonSerialize(using = ToStringSerializer.class) Long targetId,
        String targetName,
        long contacts,
        long followUps,
        long contracts,
        long quotations,
        long attachments,
        boolean mergeable,
        String blockedReason
) {
}
