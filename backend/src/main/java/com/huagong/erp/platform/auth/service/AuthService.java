package com.huagong.erp.platform.auth.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.dto.LoginRequest;
import com.huagong.erp.platform.auth.dto.LoginResponse;
import com.huagong.erp.platform.auth.dto.UserInfoResponse;
import com.huagong.erp.platform.auth.security.JwtService;
import com.huagong.erp.platform.auth.security.LoginAttemptService;
import com.huagong.erp.platform.auth.security.LoginUser;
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

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklistService blacklistService;
    private final LoginAttemptService loginAttemptService;

    public LoginResponse login(LoginRequest request, String ip, String ua) {
        String username = request.userName().trim();
        if (loginAttemptService.isLocked(username)) {
            throw new BizException(ErrorCode.FORBIDDEN, "登录失败次数过多，请稍后再试");
        }

        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .eq(SysUser::getTenantId, TenantContext.DEFAULT_TENANT_ID)
                .last("limit 1"));

        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptService.onFailure(username);
            writeLoginLog(username, ip, ua, false, "用户名或密码错误");
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }

        if (!Integer.valueOf(1).equals(user.getStatus())) {
            writeLoginLog(username, ip, ua, false, "账号已停用");
            throw new BizException(ErrorCode.FORBIDDEN, "账号已停用");
        }

        loginAttemptService.onSuccess(username);
        user.setLastLoginAt(LocalDateTime.now());
        user.setLastLoginIp(ip);
        userMapper.updateById(user);
        writeLoginLog(username, ip, ua, true, "登录成功");

        LoginUser loginUser = toLoginUser(user);
        return new LoginResponse(jwtService.createAccessToken(loginUser), jwtService.createRefreshToken(loginUser));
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

        Long userId = Long.valueOf(claims.getSubject());
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BizException(ErrorCode.LOGOUT);
        }

        blacklistService.blacklist(claims.getId(), claims.getExpiration());
        LoginUser loginUser = toLoginUser(user);
        return new LoginResponse(jwtService.createAccessToken(loginUser), jwtService.createRefreshToken(loginUser));
    }

    public void logout(String accessToken, String refreshToken) {
        blacklist(accessToken);
        blacklist(refreshToken);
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
        return new UserInfoResponse(String.valueOf(userId), user.getUsername(), roles, buttons);
    }

    private LoginUser toLoginUser(SysUser user) {
        List<String> roles = roleMapper.selectByUserId(user.getId()).stream()
                .map(SysRole::getCode)
                .toList();
        return new LoginUser(user.getId(), user.getUsername(), roles);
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
        log.setTenantId(TenantContext.DEFAULT_TENANT_ID);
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
