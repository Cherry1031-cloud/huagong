package com.huagong.erp.platform.performance.attendance.dto;

public record NextPunchView(
        int slotNo,
        String clockType,
        String label,
        String start,
        String end
) {
}
