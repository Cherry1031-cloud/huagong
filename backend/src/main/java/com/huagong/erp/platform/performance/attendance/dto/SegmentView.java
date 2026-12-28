package com.huagong.erp.platform.performance.attendance.dto;

import java.time.LocalDateTime;

public record SegmentView(
        int slotNo,
        String label,
        String start,
        String end,
        LocalDateTime inTime,
        LocalDateTime outTime,
        String inStatus,
        String outStatus,
        boolean complete,
        boolean missing
) {
}
