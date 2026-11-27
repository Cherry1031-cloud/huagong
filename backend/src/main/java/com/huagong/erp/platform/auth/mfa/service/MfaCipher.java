package com.huagong.erp.platform.auth.mfa.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Encrypts TOTP secrets at rest with AES-256-GCM. Keys come from
 * MFA_SECRET_KEYS (comma-separated, first is active). Old keys stay usable for
 * decryption during rotation; new enrollments use the first key.
 */
@Component
public class MfaCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final List<SecretKeySpec> keys;
    private final SecureRandom random = new SecureRandom();

    public MfaCipher(@Value("${app.security.mfa-secret-keys:}") String rawKeys,
                     @Value("${app.security.mfa-secret-key}") String legacyKey) {
        List<String> values = StringUtils.hasText(rawKeys)
                ? Arrays.stream(rawKeys.split(",")).map(String::trim).filter(StringUtils::hasText).toList()
                : List.of(legacyKey);
        List<SecretKeySpec> parsed = new ArrayList<>();
        for (String value : values) {
            parsed.add(derive(value));
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("MFA 加密密钥不能为空");
        }
        this.keys = List.copyOf(parsed);
    }

    private static SecretKeySpec derive(String rawKey) {
        try {
            byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                    .digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("无法初始化 MFA 加密密钥", ex);
        }
    }

    public String encrypt(String plainText) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(0), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("无法加密 MFA 密钥", ex);
        }
    }

    public String decrypt(String cipherText) {
        byte[] payload = Base64.getDecoder().decode(cipherText);
        Exception last = null;
        for (SecretKeySpec key : keys) {
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES));
                byte[] plain = cipher.doFinal(payload, IV_BYTES, payload.length - IV_BYTES);
                return new String(plain, StandardCharsets.UTF_8);
            } catch (Exception ex) {
                last = ex;
            }
        }
        throw new IllegalStateException("无法解密 MFA 密钥，请检查 MFA_SECRET_KEYS 是否包含旧密钥", last);
    }
}
