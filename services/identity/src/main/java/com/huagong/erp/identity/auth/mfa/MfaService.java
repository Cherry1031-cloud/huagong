package com.huagong.erp.identity.auth.mfa;

import com.huagong.erp.identity.auth.TenantAuthRepository;
import com.huagong.erp.identity.auth.TenantAuthRepository.MfaAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Second-factor verification during login. Enrollment stays in the monolith
 * until the remaining /api/v1/auth endpoints are ported; secrets and recovery
 * codes are read from the same tenant tables and validated with the same
 * algorithms.
 */
@Service
public class MfaService {

    private static final Logger log = LoggerFactory.getLogger(MfaService.class);

    private final TenantAuthRepository repository;
    private final TotpService totpService;
    private final MfaCipher mfaCipher;

    public MfaService(TenantAuthRepository repository, TotpService totpService, MfaCipher mfaCipher) {
        this.repository = repository;
        this.totpService = totpService;
        this.mfaCipher = mfaCipher;
    }

    public boolean isEnabled(JdbcTemplate jdbc, long tenantId, long userId) {
        return repository.findMfa(jdbc, tenantId, userId)
                .map(MfaAccount::usable)
                .orElse(false);
    }

    /**
     * Accepts either a TOTP code or an unused recovery code. A recovery code
     * is removed atomically on success.
     */
    public boolean verifyLogin(JdbcTemplate jdbc, long tenantId, long userId, String code) {
        Optional<MfaAccount> found = repository.findMfa(jdbc, tenantId, userId);
        if (found.isEmpty() || !found.get().usable()) {
            return false;
        }
        MfaAccount mfa = found.get();
        String plainSecret;
        try {
            plainSecret = mfaCipher.decrypt(mfa.secret());
        } catch (RuntimeException ex) {
            log.error("cannot decrypt TOTP secret for user {}: {}", userId, ex.getMessage());
            return false;
        }
        if (totpService.verify(plainSecret, code)) {
            return true;
        }
        return consumeRecoveryCode(jdbc, mfa, code);
    }

    private boolean consumeRecoveryCode(JdbcTemplate jdbc, MfaAccount mfa, String code) {
        String normalized = normalizeRecoveryCode(code);
        if (normalized.length() != 8) {
            return false;
        }
        String hash = sha256(normalized);
        List<String> hashes = recoveryCodeList(mfa.recoveryCodes());
        int index = hashes.indexOf(hash);
        if (index < 0) {
            return false;
        }
        hashes.remove(index);
        String remaining = String.join(",", hashes);
        return repository.consumeRecoveryCode(jdbc, mfa.id(), mfa.recoveryCodes(), remaining);
    }

    private static List<String> recoveryCodeList(String codes) {
        if (!StringUtils.hasText(codes)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(codes.split(",")));
    }

    public static String normalizeRecoveryCode(String code) {
        if (code == null) {
            return "";
        }
        return code.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    public static String hashRecoveryCode(String code) {
        return sha256(normalizeRecoveryCode(code));
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("无法处理恢复码", ex);
        }
    }
}
