package com.huagong.erp.platform.tenant.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.tenant.dto.DunningReceiptRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Receives SMS gateway delivery callbacks. Callers must sign
 * {@code messageId|status} with HMAC-SHA256 using SMS_WEBHOOK_TOKEN.
 */
@Service
@RequiredArgsConstructor
public class DunningReceiptService {

    private final DunningNotifier notifier;

    @Value("${app.billing.sms-token:}")
    private String token;

    public void receive(DunningReceiptRequest request, String signature) {
        if (!StringUtils.hasText(token)) {
            throw new BizException(ErrorCode.FORBIDDEN, "未配置短信回执密钥");
        }
        if (!StringUtils.hasText(signature) || !verify(request, signature)) {
            throw new BizException(ErrorCode.FORBIDDEN, "回执签名不正确");
        }
        notifier.recordReceipt(request.messageId(), request.status(), request.deliveredAt());
    }

    boolean verify(DunningReceiptRequest request, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sha256Key(token), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(
                    (request.messageId() + "|" + request.status()).getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    signature.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII));
        } catch (Exception ex) {
            return false;
        }
    }

    private static byte[] sha256Key(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    }
}
