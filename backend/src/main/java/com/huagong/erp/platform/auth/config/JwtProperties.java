package com.huagong.erp.platform.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    private String secret;

    private String issuer = "huagong-erp";

    private Duration accessTtl = Duration.ofHours(2);

    private Duration refreshTtl = Duration.ofDays(7);

    private Duration rememberTtl = Duration.ofDays(30);

    private Duration mfaTtl = Duration.ofMinutes(5);
}
