package com.huagong.erp.platform.auth.webauthn.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.dto.LoginResponse;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.service.AuthService;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnCredentialView;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnLoginOptionsRequest;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnLoginRequest;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnOptionsView;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnRegisterRequest;
import com.huagong.erp.platform.auth.webauthn.entity.SysUserWebAuthn;
import com.huagong.erp.platform.auth.webauthn.mapper.SysUserWebAuthnMapper;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.authenticator.AuthenticatorImpl;
import com.webauthn4j.converter.exception.DataConversionException;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticatorTransport;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.server.ServerProperty;
import com.webauthn4j.verifier.exception.VerificationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebAuthnService {

    private static final String CHALLENGE_PREFIX = "huagong:webauthn:challenge:";
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private static final String TYPE_REGISTER = "REGISTER";
    private static final String TYPE_LOGIN = "LOGIN";

    private final SysUserWebAuthnMapper credentialMapper;
    private final SysUserMapper userMapper;
    private final SysTenantMapper tenantMapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final AuthService authService;

    @Value("${app.webauthn.rp-id:localhost}")
    private String rpId;

    @Value("${app.webauthn.rp-name:山东宇硕化工有限公司}")
    private String rpName;

    @Value("${app.webauthn.origin:http://localhost:9527}")
    private String origin;

    private final SecureRandom random = new SecureRandom();
    private final WebAuthnManager manager = WebAuthnManager.createNonStrictWebAuthnManager();

    public WebAuthnOptionsView registrationOptions() {
        Long userId = CurrentUser.require().id();
        SysUser user = requireUser(userId);
        byte[] challenge = randomChallenge();
        String challengeId = UUID.randomUUID().toString();
        String challengeB64 = b64url(challenge);
        saveChallenge(challengeId, TYPE_REGISTER, userId, TenantContext.getOrDefault(), challengeB64);

        Map<String, Object> publicKey = new LinkedHashMap<>();
        publicKey.put("challenge", challengeB64);
        publicKey.put("rp", Map.of("id", rpId, "name", rpName));
        publicKey.put("user", Map.of(
                "id", b64url(String.valueOf(userId).getBytes(StandardCharsets.UTF_8)),
                "name", user.getUsername(),
                "displayName", StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername()));
        publicKey.put("pubKeyCredParams", List.of(
                Map.of("type", "public-key", "alg", -7),
                Map.of("type", "public-key", "alg", -257)));
        publicKey.put("timeout", 60_000);
        publicKey.put("attestation", "none");
        publicKey.put("authenticatorSelection", Map.of(
                "residentKey", "preferred", "userVerification", "preferred"));
        publicKey.put("excludeCredentials", credentialsFor(userId).stream()
                .map(item -> Map.of("type", "public-key", "id", item.getCredentialId()))
                .toList());
        return new WebAuthnOptionsView(challengeId, publicKey);
    }

    @Transactional
    public WebAuthnCredentialView register(WebAuthnRegisterRequest request) {
        Long userId = CurrentUser.require().id();
        Challenge challenge = consumeChallenge(request.challengeId());
        if (!TYPE_REGISTER.equals(challenge.type()) || !userId.equals(challenge.userId())) {
            throw BizException.badRequest("注册挑战不匹配");
        }
        String json = toJson(request.credential());
        RegistrationData data;
        try {
            ServerProperty serverProperty = serverProperty(challenge.challenge());
            RegistrationParameters parameters = new RegistrationParameters(serverProperty,
                    List.of(new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY,
                                    COSEAlgorithmIdentifier.ES256),
                            new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY,
                                    COSEAlgorithmIdentifier.RS256)),
                    true, true);
            data = manager.verifyRegistrationResponseJSON(json, parameters);
        } catch (DataConversionException | VerificationException ex) {
            log.warn("webauthn registration failed: {}", ex.getMessage());
            throw BizException.badRequest("Passkey 注册验证失败");
        }

        byte[] credentialId = data.getAttestationObject().getAuthenticatorData()
                .getAttestedCredentialData().getCredentialId();
        String credentialIdB64 = b64url(credentialId);
        Long exists = credentialMapper.selectCount(Wrappers.<SysUserWebAuthn>lambdaQuery()
                .eq(SysUserWebAuthn::getCredentialId, credentialIdB64));
        if (exists != null && exists > 0) {
            throw BizException.conflict("该 Passkey 已注册");
        }
        SysUserWebAuthn entity = new SysUserWebAuthn();
        entity.setUserId(userId);
        entity.setCredentialId(credentialIdB64);
        entity.setName(StringUtils.hasText(request.name()) ? request.name() : "Passkey");
        entity.setRegistrationJson(json);
        entity.setSignCount(data.getAttestationObject().getAuthenticatorData().getSignCount());
        entity.setTransports(transportNames(data.getTransports()));
        credentialMapper.insert(entity);
        return toView(entity);
    }

    public WebAuthnOptionsView loginOptions(WebAuthnLoginOptionsRequest request) {
        String code = StringUtils.hasText(request.tenantCode()) ? request.tenantCode().trim() : "default";
        SysTenant tenant = tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getCode, code).last("limit 1"));
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())
                || (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(LocalDate.now()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "租户不存在、已停用或已到期");
        }
        TenantContext.set(tenant.getId());
        try {
            SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getUsername, request.userName().trim())
                    .eq(SysUser::getTenantId, tenant.getId()).last("limit 1"));
            if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
                throw new BizException(ErrorCode.UNAUTHORIZED);
            }
            List<SysUserWebAuthn> credentials = credentialsFor(user.getId());
            if (credentials.isEmpty()) {
                throw BizException.badRequest("该账号未注册 Passkey");
            }
            byte[] challenge = randomChallenge();
            String challengeId = UUID.randomUUID().toString();
            String challengeB64 = b64url(challenge);
            saveChallenge(challengeId, TYPE_LOGIN, user.getId(), tenant.getId(), challengeB64);
            Map<String, Object> publicKey = new LinkedHashMap<>();
            publicKey.put("challenge", challengeB64);
            publicKey.put("rpId", rpId);
            publicKey.put("timeout", 60_000);
            publicKey.put("userVerification", "preferred");
            publicKey.put("allowCredentials", credentials.stream()
                    .map(item -> Map.of("type", "public-key", "id", item.getCredentialId(),
                            "transports", transports(item)))
                    .toList());
            return new WebAuthnOptionsView(challengeId, publicKey);
        } finally {
            TenantContext.clear();
        }
    }

    @Transactional
    public LoginResponse login(WebAuthnLoginRequest request, String ip, String ua) {
        Challenge challenge = consumeChallenge(request.challengeId());
        if (!TYPE_LOGIN.equals(challenge.type())) {
            throw BizException.badRequest("登录挑战不匹配");
        }
        TenantContext.set(challenge.tenantId());
        try {
            SysTenant tenant = tenantMapper.selectById(challenge.tenantId());
            if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())
                    || (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(LocalDate.now()))) {
                throw new BizException(ErrorCode.FORBIDDEN, "租户不存在、已停用或已到期");
            }
            SysUser user = userMapper.selectById(challenge.userId());
            if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
                throw new BizException(ErrorCode.LOGOUT);
            }
            String credentialId = String.valueOf(request.credential().get("id"));
            SysUserWebAuthn entity = credentialMapper.selectOne(Wrappers.<SysUserWebAuthn>lambdaQuery()
                    .eq(SysUserWebAuthn::getUserId, user.getId())
                    .eq(SysUserWebAuthn::getCredentialId, credentialId)
                    .last("limit 1"));
            if (entity == null) {
                throw BizException.notFound("Passkey 未注册");
            }
            String json = toJson(request.credential());
            AuthenticationData data;
            try {
                RegistrationData registration = manager.parseRegistrationResponseJSON(entity.getRegistrationJson());
                AuthenticatorImpl authenticator = AuthenticatorImpl.createFromRegistrationData(registration);
                authenticator.setCounter(entity.getSignCount() == null ? 0 : entity.getSignCount());
                authenticator.setTransports(transportSet(entity.getTransports()));
                ServerProperty serverProperty = serverProperty(challenge.challenge());
                AuthenticationParameters parameters = new AuthenticationParameters(serverProperty, authenticator,
                        List.of(Base64.getUrlDecoder().decode(entity.getCredentialId())), true, true);
                data = manager.verifyAuthenticationResponseJSON(json, parameters);
            } catch (DataConversionException | VerificationException | IllegalArgumentException ex) {
                log.warn("webauthn login failed: {}", ex.getMessage());
                throw BizException.badRequest("Passkey 验证失败");
            }
            long signCount = data.getAuthenticatorData().getSignCount();
            if (signCount > (entity.getSignCount() == null ? 0 : entity.getSignCount())) {
                entity.setSignCount(signCount);
            }
            entity.setLastUsedAt(LocalDateTime.now());
            credentialMapper.updateById(entity);
            return authService.passkeyLogin(user, ip, ua, Boolean.TRUE.equals(request.rememberMe()));
        } finally {
            TenantContext.clear();
        }
    }

    public List<WebAuthnCredentialView> list() {
        return credentialsFor(CurrentUser.require().id()).stream().map(this::toView).toList();
    }

    @Transactional
    public void delete(Long id) {
        SysUserWebAuthn entity = credentialMapper.selectById(id);
        if (entity == null || !entity.getUserId().equals(CurrentUser.require().id())) {
            throw BizException.notFound("Passkey 不存在");
        }
        credentialMapper.hardDelete(TenantContext.getOrDefault(), id);
    }

    private List<SysUserWebAuthn> credentialsFor(Long userId) {
        return credentialMapper.selectList(Wrappers.<SysUserWebAuthn>lambdaQuery()
                .eq(SysUserWebAuthn::getUserId, userId)
                .orderByAsc(SysUserWebAuthn::getId));
    }

    private ServerProperty serverProperty(String challengeB64) {
        return new ServerProperty(new Origin(origin), rpId,
                new DefaultChallenge(Base64.getUrlDecoder().decode(challengeB64)));
    }

    private void saveChallenge(String challengeId, String type, Long userId, Long tenantId, String challenge) {
        try {
            redis.opsForValue().set(CHALLENGE_PREFIX + challengeId,
                    type + "|" + userId + "|" + tenantId + "|" + challenge, CHALLENGE_TTL);
        } catch (RuntimeException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "无法保存 WebAuthn 挑战");
        }
    }

    private Challenge consumeChallenge(String challengeId) {
        String value;
        try {
            value = redis.opsForValue().getAndDelete(CHALLENGE_PREFIX + challengeId);
        } catch (RuntimeException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "无法读取 WebAuthn 挑战");
        }
        if (!StringUtils.hasText(value)) {
            throw BizException.badRequest("挑战已过期，请重新操作");
        }
        String[] parts = value.split("\\|", 4);
        return new Challenge(parts[0], Long.valueOf(parts[1]), Long.valueOf(parts[2]), parts[3]);
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return user;
    }

    private WebAuthnCredentialView toView(SysUserWebAuthn entity) {
        return new WebAuthnCredentialView(entity.getId(), entity.getName(),
                entity.getCreatedAt(), entity.getLastUsedAt());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw BizException.badRequest("Passkey 数据格式不正确");
        }
    }

    private static byte[] randomChallenge() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }

    private static String b64url(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static String transportNames(Set<AuthenticatorTransport> transports) {
        if (transports == null) {
            return null;
        }
        return transports.stream().map(AuthenticatorTransport::getValue)
                .collect(Collectors.joining(","));
    }

    private static Set<AuthenticatorTransport> transportSet(String value) {
        if (!StringUtils.hasText(value)) {
            return Set.of();
        }
        return java.util.Arrays.stream(value.split(","))
                .map(AuthenticatorTransport::create)
                .collect(Collectors.toSet());
    }

    private static List<String> transports(SysUserWebAuthn entity) {
        if (!StringUtils.hasText(entity.getTransports())) {
            return List.of();
        }
        return java.util.Arrays.asList(entity.getTransports().split(","));
    }

    private record Challenge(String type, Long userId, Long tenantId, String challenge) {
    }
}
