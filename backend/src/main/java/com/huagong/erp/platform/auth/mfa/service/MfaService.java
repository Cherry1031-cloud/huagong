package com.huagong.erp.platform.auth.mfa.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.platform.auth.mfa.dto.MfaSetupView;
import com.huagong.erp.platform.auth.mfa.dto.MfaStatusView;
import com.huagong.erp.platform.auth.mfa.entity.SysUserMfa;
import com.huagong.erp.platform.auth.mfa.mapper.SysUserMfaMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MfaService {

    private static final int RECOVERY_CODE_COUNT = 10;
    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final SysUserMfaMapper mfaMapper;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final MfaCipher mfaCipher;
    private final QrCodeService qrCodeService;
    private final SecureRandom random = new SecureRandom();

    @Value("${app.security.mfa-issuer:山东宇硕化工有限公司}")
    private String issuer;

    public boolean isEnabled(Long userId) {
        SysUserMfa mfa = find(userId);
        return mfa != null && Integer.valueOf(1).equals(mfa.getEnabled());
    }

    public MfaStatusView status(Long userId) {
        SysUserMfa mfa = find(userId);
        if (mfa == null || !Integer.valueOf(1).equals(mfa.getEnabled())) {
            return new MfaStatusView(false, 0, null);
        }
        return new MfaStatusView(true, recoveryCodeList(mfa).size(), mfa.getConfirmedAt());
    }

    @Transactional
    public MfaSetupView beginSetup(Long userId, String username) {
        SysUserMfa mfa = find(userId);
        if (mfa != null && Integer.valueOf(1).equals(mfa.getEnabled())) {
            throw BizException.conflict("两步验证已启用");
        }
        String secret = totpService.generateSecret();
        if (mfa == null) {
            mfa = new SysUserMfa();
            mfa.setUserId(userId);
            mfa.setEnabled(0);
            mfa.setSecret(mfaCipher.encrypt(secret));
            mfaMapper.insert(mfa);
        } else {
            mfa.setSecret(mfaCipher.encrypt(secret));
            mfa.setEnabled(0);
            mfa.setRecoveryCodes(null);
            mfa.setConfirmedAt(null);
            mfaMapper.updateById(mfa);
        }
        String uri = totpService.otpauthUri(issuer, username, secret);
        return new MfaSetupView(secret, uri, qrCodeService.pngDataUrl(uri), issuer);
    }

    @Transactional
    public List<String> enable(Long userId, String password, String code) {
        SysUserMfa mfa = find(userId);
        if (mfa == null || !StringUtils.hasText(mfa.getSecret())) {
            throw BizException.badRequest("请先发起两步验证绑定");
        }
        if (Integer.valueOf(1).equals(mfa.getEnabled())) {
            throw BizException.conflict("两步验证已启用");
        }
        requirePassword(userId, password);
        if (!totpService.verify(mfaCipher.decrypt(mfa.getSecret()), code)) {
            throw BizException.badRequest("动态验证码不正确");
        }
        List<String> codes = generateRecoveryCodes();
        mfa.setEnabled(1);
        mfa.setRecoveryCodes(encodeHashes(codes));
        mfa.setConfirmedAt(LocalDateTime.now());
        mfaMapper.updateById(mfa);
        return codes;
    }

    @Transactional
    public void disable(Long userId, String password, String code) {
        requirePassword(userId, password);
        SysUserMfa mfa = find(userId);
        if (mfa == null || !Integer.valueOf(1).equals(mfa.getEnabled())) {
            throw BizException.badRequest("两步验证未启用");
        }
        if (!totpService.verify(mfaCipher.decrypt(mfa.getSecret()), code)) {
            throw BizException.badRequest("动态验证码不正确");
        }
        mfa.setEnabled(0);
        mfa.setSecret("");
        mfa.setRecoveryCodes(null);
        mfa.setConfirmedAt(null);
        mfaMapper.updateById(mfa);
    }

    @Transactional
    public List<String> regenerateRecoveryCodes(Long userId, String code) {
        SysUserMfa mfa = find(userId);
        if (mfa == null || !Integer.valueOf(1).equals(mfa.getEnabled())) {
            throw BizException.badRequest("两步验证未启用");
        }
        if (!totpService.verify(mfaCipher.decrypt(mfa.getSecret()), code)) {
            throw BizException.badRequest("动态验证码不正确");
        }
        List<String> codes = generateRecoveryCodes();
        mfa.setRecoveryCodes(encodeHashes(codes));
        mfaMapper.updateById(mfa);
        return codes;
    }

    /**
     * Administrator recovery for a lost device: clears the enrollment so the
     * user can bind again on next login.
     */
    @Transactional
    public void reset(Long userId) {
        SysUserMfa mfa = find(userId);
        if (mfa == null) {
            return;
        }
        mfa.setEnabled(0);
        mfa.setSecret("");
        mfa.setRecoveryCodes(null);
        mfa.setConfirmedAt(null);
        mfaMapper.updateById(mfa);
    }

    /**
     * Checks a TOTP code or a one-time recovery code. Used during login only.
     */
    @Transactional
    public boolean verifyLogin(Long userId, String code) {
        SysUserMfa mfa = find(userId);
        if (mfa == null || !Integer.valueOf(1).equals(mfa.getEnabled())) {
            return false;
        }
        if (totpService.verify(mfaCipher.decrypt(mfa.getSecret()), code)) {
            return true;
        }
        return consumeRecoveryCode(mfa, code);
    }

    private boolean consumeRecoveryCode(SysUserMfa mfa, String code) {
        String normalized = normalizeRecoveryCode(code);
        if (normalized.length() != 8) {
            return false;
        }
        String hash = sha256(normalized);
        List<String> hashes = recoveryCodeList(mfa);
        int index = hashes.indexOf(hash);
        if (index < 0) {
            return false;
        }
        hashes.remove(index);
        mfa.setRecoveryCodes(String.join(",", hashes));
        mfaMapper.updateById(mfa);
        return true;
    }

    private void requirePassword(Long userId, String password) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw BizException.badRequest("密码不正确");
        }
    }

    private SysUserMfa find(Long userId) {
        return mfaMapper.selectOne(Wrappers.<SysUserMfa>lambdaQuery()
                .eq(SysUserMfa::getUserId, userId)
                .last("limit 1"));
    }

    private List<String> recoveryCodeList(SysUserMfa mfa) {
        if (!StringUtils.hasText(mfa.getRecoveryCodes())) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(mfa.getRecoveryCodes().split(",")));
    }

    private List<String> generateRecoveryCodes() {
        List<String> codes = new ArrayList<>(RECOVERY_CODE_COUNT);
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            StringBuilder value = new StringBuilder(9);
            for (int j = 0; j < 8; j++) {
                if (j == 4) {
                    value.append('-');
                }
                value.append(RECOVERY_ALPHABET.charAt(random.nextInt(RECOVERY_ALPHABET.length())));
            }
            codes.add(value.toString());
        }
        return codes;
    }

    private static String encodeHashes(List<String> codes) {
        return codes.stream()
                .map(MfaService::normalizeRecoveryCode)
                .map(MfaService::sha256)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private static String normalizeRecoveryCode(String code) {
        if (code == null) {
            return "";
        }
        return code.toUpperCase().replaceAll("[^A-Z0-9]", "");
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
