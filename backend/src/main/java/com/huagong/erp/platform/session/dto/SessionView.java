package com.huagong.erp.platform.session.dto;

public record SessionView(
        String sessionId,
        String userId,
        String username,
        String ip,
        String userAgent,
        String loginAt,
        String lastSeenAt,
        String expiresAt
) {
}
