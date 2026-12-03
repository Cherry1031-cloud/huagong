package com.huagong.erp.identity.auth;

import org.springframework.http.server.reactive.ServerHttpRequest;

import java.net.InetSocketAddress;

/**
 * Client address resolved the same way as the monolith: proxy headers first,
 * then the socket address. The user agent is stored on login logs.
 */
public record ClientInfo(String ip, String userAgent) {

    public static ClientInfo from(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return new ClientInfo(forwarded.split(",")[0].trim(), request.getHeaders().getFirst("User-Agent"));
        }
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return new ClientInfo(realIp.trim(), request.getHeaders().getFirst("User-Agent"));
        }
        InetSocketAddress remote = request.getRemoteAddress();
        String ip = remote == null || remote.getAddress() == null
                ? null : remote.getAddress().getHostAddress();
        return new ClientInfo(ip, request.getHeaders().getFirst("User-Agent"));
    }
}
