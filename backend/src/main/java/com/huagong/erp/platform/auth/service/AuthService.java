package com.huagong.erp.platform.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.dto.ChangePasswordRequest;
import com.huagong.erp.platform.auth.dto.LoginRequest;
import com.huagong.erp.platform.auth.dto.LoginResponse;
import com.huagong.erp.platform.auth.dto.ProfileResponse;
import com.huagong.erp.platform.auth.dto.ProfileUpdateRequest;
import com.huagong.erp.platform.auth.dto.UserInfoResponse;
import com.huagong.erp.platform.auth.mfa.dto.MfaVerifyRequest;
import com.huagong.erp.platform.auth.mfa.service.MfaService;
import com.huagong.erp.platform.dept.entity.SysDept;
import com.huagong.erp.platform.dept.mapper.SysDeptMapper;
import com.huagong.erp.platform.post.entity.SysPost;
import com.huagong.erp.platform.post.mapper.SysPostMapper;
import com.huagong.erp.platform.auth.security.JwtService;
import com.huagong.erp.platform.auth.security.LoginAttemptService;
import com.huagong.erp.platform.auth.security.LoginRateLimitService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.LoginUserService;
import com.huagong.erp.platform.auth.security.PasswordPolicy;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.auth.security.TokenBlacklistService;
import com.huagong.erp.platform.log.entity.SysLoginLog;
import com.huagong.erp.platform.log.mapper.SysLoginLogMapper;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.role.entity.SysRole;
import com.huagong.erp.platform.role.mapper.SysRoleMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysDeptMapper deptMapper;
    private final SysPostMapper postMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginUserService loginUserService;
    private final SysTenantMapper tenantMapper;
    private final TokenBlacklistService blacklistService;
    private final LoginAttemptService loginAttemptService;
    private final LoginRateLimitService loginRateLimitService;
    private final MfaService mfaService;
    private final com.huagong.erp.platform.session.service.SessionRegistryService sessionRegistryService;

    public LoginResponse login(LoginRequest request, String ip, String ua) {
        String username = request.userName().trim();
        SysTenant tenant = StringUtils.hasText(request.tenantCode())
                ? requireActiveTenant(request.tenantCode().trim().toLowerCase())
                : resolveTenantByCredentials(username, request.password());
        TenantContext.set(tenant.getId());
        try {
            loginRateLimitService.assertAllowed(ip);
            String loginKey = tenant.getCode() + ":" + username;
            if (loginAttemptService.isLocked(loginKey)) {
                throw new BizException(ErrorCode.FORBIDDEN, "登录失败次数过多，请稍后再试");
            }

            SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getUsername, username)
                    .eq(SysUser::getTenantId, tenant.getId())
                    .last("limit 1"));

            if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                loginAttemptService.onFailure(loginKey);
                loginRateLimitService.recordFailure(ip);
                writeLoginLog(username, ip, ua, false, "用户名或密码错误");
                throw new BizException(ErrorCode.UNAUTHORIZED);
            }

            if (!Integer.valueOf(1).equals(user.getStatus())) {
                loginRateLimitService.recordFailure(ip);
                writeLoginLog(username, ip, ua, false, "账号已停用");
                throw new BizException(ErrorCode.FORBIDDEN, "账号已停用");
            }

            loginAttemptService.onSuccess(loginKey);
            LoginUser loginUser = loginUserService.build(user);
            boolean rememberMe = Boolean.TRUE.equals(request.rememberMe());
            if (mfaService.isEnabled(user.getId())) {
                // Password is correct; issue a short-lived challenge token and
                // defer the login log until the second factor is verified.
                return LoginResponse.mfaChallenge(jwtService.createMfaToken(loginUser, rememberMe));
            }
            user.setLastLoginAt(LocalDateTime.now());
            user.setLastLoginIp(ip);
            userMapper.updateById(user);
            writeLoginLog(username, ip, ua, true, "登录成功");

            boolean setupRequired = Integer.valueOf(1).equals(tenant.getRequireMfa());
            return registerSession(LoginResponse.tokens(jwtService.createAccessToken(loginUser),
                    jwtService.createRefreshToken(loginUser, rememberMe), setupRequired), ip, ua);
        } finally {
            TenantContext.clear();
        }
    }

    private SysTenant requireActiveTenant(String code) {
        SysTenant tenant = tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getCode, code)
                .last("limit 1"));
        if (!isTenantActive(tenant)) {
            throw new BizException(ErrorCode.FORBIDDEN, "租户不存在、已停用或已到期");
        }
        return tenant;
    }

    private SysTenant requireActiveTenantById(Long tenantId) {
        SysTenant tenant = tenantId == null ? null : tenantMapper.selectById(tenantId);
        if (!isTenantActive(tenant)) {
            throw new BizException(ErrorCode.FORBIDDEN, "租户不存在、已停用或已到期");
        }
        return tenant;
    }

    private static boolean isTenantActive(SysTenant tenant) {
        return tenant != null
                && Integer.valueOf(1).equals(tenant.getStatus())
                && (tenant.getExpireAt() == null || !tenant.getExpireAt().isBefore(LocalDate.now()));
    }

    /**
     * Mobile clients sign in with only username and password. Match the
     * credentials against same-named accounts in any active tenant; when
     * nothing matches, fall back to the default tenant so lockout and error
     * messaging stay identical to the explicit-tenant path.
     */
    private SysTenant resolveTenantByCredentials(String username, String password) {
        List<SysUser> candidates = userMapper.selectByUsernameAcrossTenants(username);
        if (candidates.isEmpty()) {
            return requireActiveTenant("default");
        }
        List<SysUser> matched = new ArrayList<>();
        for (SysUser candidate : candidates) {
            // Skip accounts in expired/disabled tenants so one stale tenant cannot shadow an active one.
            SysTenant candidateTenant = tenantMapper.selectById(candidate.getTenantId());
            if (!isTenantActive(candidateTenant)) {
                continue;
            }
            if (passwordEncoder.matches(password, candidate.getPasswordHash())) {
                matched.add(candidate);
            }
        }
        if (matched.size() == 1) {
            return requireActiveTenantById(matched.get(0).getTenantId());
        }
        if (matched.size() > 1) {
            for (SysUser candidate : matched) {
                SysTenant tenant = tenantMapper.selectById(candidate.getTenantId());
                if (isTenantActive(tenant) && "default".equalsIgnoreCase(tenant.getCode())) {
                    return tenant;
                }
            }
            throw new BizException(ErrorCode.FORBIDDEN, "该账号存在于多个租户，请使用租户编码登录");
        }
        return requireActiveTenant("default");
    }

    public LoginResponse verifyMfa(MfaVerifyRequest request, String ip, String ua) {
        Claims claims;
        try {
            claims = jwtService.parse(request.mfaToken());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        if (!JwtService.TYPE_MFA.equals(claims.get("type", String.class))
                || blacklistService.isBlacklisted(claims.getId())) {
            throw new BizException(ErrorCode.LOGOUT);
        }

        Object tenantClaim = claims.get("tenantId");
        TenantContext.set(tenantClaim instanceof Number number
                ? number.longValue() : TenantContext.DEFAULT_TENANT_ID);
        try {
            SysTenant tenant = tenantMapper.selectById(TenantContext.get());
            if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())
                    || (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(LocalDate.now()))) {
                throw new BizException(ErrorCode.FORBIDDEN, "租户不存在、已停用或已到期");
            }
            Long userId = Long.valueOf(claims.getSubject());
            SysUser user = userMapper.selectById(userId);
            if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
                throw new BizException(ErrorCode.LOGOUT);
            }

            String attemptKey = "mfa:" + tenant.getId() + ":" + userId;
            if (loginAttemptService.isLocked(attemptKey)) {
                throw new BizException(ErrorCode.FORBIDDEN, "动态验证码错误次数过多，请稍后再试");
            }
            if (!mfaService.verifyLogin(userId, request.code())) {
                loginAttemptService.onFailure(attemptKey);
                writeLoginLog(user.getUsername(), ip, ua, false, "动态验证码错误");
                throw new BizException(ErrorCode.UNAUTHORIZED, "动态验证码不正确");
            }

            loginAttemptService.onSuccess(attemptKey);
            blacklistService.blacklist(claims.getId(), claims.getExpiration());
            user.setLastLoginAt(LocalDateTime.now());
            user.setLastLoginIp(ip);
            userMapper.updateById(user);
            writeLoginLog(user.getUsername(), ip, ua, true, "登录成功");

            LoginUser loginUser = loginUserService.build(user);
            boolean rememberMe = Boolean.TRUE.equals(claims.get("remember", Boolean.class));
            return registerSession(LoginResponse.tokens(jwtService.createAccessToken(loginUser),
                    jwtService.createRefreshToken(loginUser, rememberMe)), ip, ua);
        } finally {
            TenantContext.clear();
        }
    }

    /**
     * Issues tokens after a successful WebAuthn assertion. The caller must set
     * TenantContext and load an active user.
     */
    public LoginResponse passkeyLogin(SysUser user, String ip, String ua, boolean rememberMe) {
        user.setLastLoginAt(LocalDateTime.now());
        user.setLastLoginIp(ip);
        userMapper.updateById(user);
        writeLoginLog(user.getUsername(), ip, ua, true, "Passkey 登录成功");
        LoginUser loginUser = loginUserService.build(user);
        return registerSession(LoginResponse.tokens(jwtService.createAccessToken(loginUser),
                jwtService.createRefreshToken(loginUser, rememberMe)), ip, ua);
    }

    public LoginResponse refresh(String refreshToken) {
        Claims claims;
        try {
            claims = jwtService.parse(refreshToken);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BizException(ErrorCode.LOGOUT);
        }

        if (!JwtService.TYPE_REFRESH.equals(claims.get("type", String.class))
                || blacklistService.isBlacklisted(claims.getId())) {
            throw new BizException(ErrorCode.LOGOUT);
        }

        Object tenantClaim = claims.get("tenantId");
        TenantContext.set(tenantClaim instanceof Number number
                ? number.longValue() : TenantContext.DEFAULT_TENANT_ID);
        try {
            Long userId = Long.valueOf(claims.getSubject());
            SysUser user = userMapper.selectById(userId);
            if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
                throw new BizException(ErrorCode.LOGOUT);
            }

            blacklistService.blacklist(claims.getId(), claims.getExpiration());
            LoginUser loginUser = loginUserService.build(user);
            boolean rememberMe = Boolean.TRUE.equals(claims.get("remember", Boolean.class));
            sessionRegistryService.removeSessionByRefreshToken(refreshToken);
            return registerSession(LoginResponse.tokens(jwtService.createAccessToken(loginUser),
                    jwtService.createRefreshToken(loginUser, rememberMe)));
        } finally {
            TenantContext.clear();
        }
    }

    public void logout(String accessToken, String refreshToken) {
        blacklist(accessToken);
        blacklist(refreshToken);
        sessionRegistryService.removeByTokens(accessToken, refreshToken);
    }

    private LoginResponse registerSession(LoginResponse response) {
        return registerSession(response, null, null);
    }

    private LoginResponse registerSession(LoginResponse response, String ip, String ua) {
        sessionRegistryService.record(response.token(), response.refreshToken(), ip, ua);
        return response;
    }

    public UserInfoResponse getUserInfo(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        List<String> roles = roleMapper.selectByUserId(userId).stream()
                .map(SysRole::getCode)
                .toList();
        List<String> buttons = menuMapper.selectPermissionsByUserId(userId);
        SysTenant tenant = tenantMapper.selectById(user.getTenantId());
        return new UserInfoResponse(
                String.valueOf(userId),
                user.getUsername(),
                roles,
                buttons,
                Integer.valueOf(1).equals(user.getMustChangePassword()),
                String.valueOf(user.getTenantId()),
                tenant == null ? null : tenant.getCode());
    }

    public ProfileResponse profile(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        SysDept dept = user.getDeptId() == null ? null : deptMapper.selectById(user.getDeptId());
        SysPost post = user.getPostId() == null ? null : postMapper.selectById(user.getPostId());
        List<ProfileResponse.RoleRef> roles = roleMapper.selectByUserId(userId).stream()
                .map(role -> new ProfileResponse.RoleRef(role.getId(), role.getCode(), role.getName()))
                .toList();
        return new ProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getRealName(),
                user.getNickname(),
                user.getPhone(),
                user.getEmail(),
                user.getAvatar(),
                dept == null ? null : dept.getName(),
                post == null ? null : post.getName(),
                roles,
                menuMapper.selectPermissionsByUserId(userId),
                user.getCreatedAt());
    }

    @Transactional
    public ProfileResponse updateProfile(Long userId, ProfileUpdateRequest request) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        user.setRealName(trimToNull(request.realName()));
        user.setNickname(trimToNull(request.nickname()));
        user.setPhone(trimToNull(request.phone()));
        user.setEmail(trimToNull(request.email()));
        userMapper.updateById(user);
        return profile(userId);
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request, String accessToken) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw BizException.badRequest("原密码不正确");
        }
        PasswordPolicy.validate(request.newPassword());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(0);
        userMapper.updateById(user);
        blacklist(accessToken);
    }

    private void blacklist(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            Claims claims = jwtService.parse(token);
            blacklistService.blacklist(claims.getId(), claims.getExpiration());
        } catch (JwtException | IllegalArgumentException ignored) {
            // expired or malformed tokens are already unusable
        }
    }

    private void writeLoginLog(String username, String ip, String ua, boolean success, String message) {
        SysLoginLog log = new SysLoginLog();
        log.setTenantId(TenantContext.getOrDefault());
        log.setUsername(username);
        log.setIp(ip);
        log.setUa(truncate(ua, 500));
        log.setSuccess(success ? 1 : 0);
        log.setMessage(message);
        log.setCreatedAt(LocalDateTime.now());
        loginLogMapper.insert(log);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
