package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.platform.tenant.dto.DunningReceiptRequest;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class DunningReceiptServiceTest {

    @Test
    void verifiesHmacSignature() throws Exception {
        DunningReceiptService service = new DunningReceiptService(mock(DunningNotifier.class));
        ReflectionTestUtils.setField(service, "token", "receipt-secret");
        DunningReceiptRequest request = new DunningReceiptRequest("provider-1", "DELIVERED", null);

        String signature = sign("receipt-secret", "provider-1|DELIVERED");
        assertThat(service.verify(request, signature)).isTrue();
        assertThat(service.verify(request, signature.toUpperCase())).isTrue();
        assertThat(service.verify(request, "bad")).isFalse();
    }

    private static String sign(String token, String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        byte[] key = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}
