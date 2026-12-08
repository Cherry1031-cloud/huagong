package com.huagong.erp.identity.auth.mfa;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpServiceTest {

    private final TotpService totp = new TotpService();

    @Test
    void matchesRfc6238Sha1Vector() {
        // RFC 6238 SHA-1 test secret "12345678901234567890"; T=59s is counter 1.
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

        assertThat(totp.generate(secret, 1)).isEqualTo(287082);
        assertThat(totp.generate(secret, 0)).isEqualTo(755224);
    }

    @Test
    void verifiesCurrentCodeWithinWindow() {
        String secret = totp.generateSecret();
        long step = Instant.now().getEpochSecond() / 30;
        String code = "%06d".formatted(totp.generate(secret, step));

        assertThat(totp.verify(secret, code)).isTrue();
    }

    @Test
    void rejectsMalformedOrWrongCodes() {
        String secret = totp.generateSecret();

        assertThat(totp.verify(secret, "12345")).isFalse();
        assertThat(totp.verify(secret, "abcdef")).isFalse();
        assertThat(totp.verify(secret, null)).isFalse();
        assertThat(totp.verify(null, "123456")).isFalse();
        assertThat(totp.verify(secret, "000000")).isFalse();
    }

    @Test
    void buildsOtpAuthUri() {
        String uri = totp.otpauthUri("山东宇硕化工有限公司", "alice", "SECRET");

        assertThat(uri).startsWith("otpauth://totp/");
        assertThat(uri).contains("secret=SECRET");
        assertThat(uri).contains("digits=6");
        assertThat(uri).contains("period=30");
    }
}
