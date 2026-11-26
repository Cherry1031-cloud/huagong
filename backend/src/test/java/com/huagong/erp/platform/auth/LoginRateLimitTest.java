package com.huagong.erp.platform.auth;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.security.LoginRateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class LoginRateLimitTest {

    @Autowired
    private LoginRateLimitService rateLimitService;

    @Value("${app.security.ip-failure-limit:30}")
    private int limit;

    @Test
    void blocksIpAfterTooManyFailures() {
        String ip = "test-" + UUID.randomUUID();
        for (int i = 0; i < limit; i++) {
            rateLimitService.recordFailure(ip);
        }
        assertThatThrownBy(() -> rateLimitService.assertAllowed(ip))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("登录尝试过于频繁");

        assertThatCode(() -> rateLimitService.assertAllowed(ip + "-other"))
                .doesNotThrowAnyException();
    }
}
