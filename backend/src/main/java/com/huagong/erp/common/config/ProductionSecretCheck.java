package com.huagong.erp.common.config;

import com.huagong.erp.platform.auth.config.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Refuses to boot the prod profile with development secrets, and warns when
 * data-store credentials are empty. Development and test profiles are exempt.
 */
@Component
@RequiredArgsConstructor
public class ProductionSecretCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductionSecretCheck.class);

    private static final String DEV_JWT_SECRET = "huagong-erp-dev-secret-change-me-please-32bytes";
    private static final String DEV_MFA_KEY = "huagong-erp-dev-mfa-key-change-me";

    private final Environment environment;
    private final JwtProperties jwtProperties;

    @Value("${app.security.mfa-secret-key:}")
    private String mfaKey;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (!environment.matchesProfiles("prod")) {
            return;
        }
        if (!StringUtils.hasText(jwtProperties.getSecret())
                || DEV_JWT_SECRET.equals(jwtProperties.getSecret())
                || jwtProperties.getSecret().contains("change-me")) {
            throw new IllegalStateException("生产环境必须通过 JWT_SECRET 配置至少 32 字节的独立密钥");
        }
        if (!StringUtils.hasText(mfaKey) || DEV_MFA_KEY.equals(mfaKey) || mfaKey.contains("change-me")) {
            throw new IllegalStateException("生产环境必须通过 MFA_SECRET_KEY 配置独立的 MFA 加密密钥");
        }
        if (jwtProperties.getSecret().equals(mfaKey)) {
            throw new IllegalStateException("JWT_SECRET 与 MFA_SECRET_KEY 不能相同");
        }
        if (!StringUtils.hasText(dbPassword)) {
            log.warn("生产环境数据库密码为空，请确认使用 IAM/证书认证或配置 DB_PASSWORD");
        }
        if (!StringUtils.hasText(redisPassword)) {
            log.warn("生产环境 Redis 未配置密码，请确认网络隔离或配置 REDIS_PASSWORD");
        }
    }
}
