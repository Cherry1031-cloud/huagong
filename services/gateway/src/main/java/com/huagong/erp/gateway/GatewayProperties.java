package com.huagong.erp.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        String upstream,
        String jwtSecret
) {
}
