package com.huagong.erp.platform.auth.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.dto.ChangePasswordRequest;
import com.huagong.erp.platform.auth.dto.LoginRequest;
import com.huagong.erp.platform.auth.dto.LoginResponse;
import com.huagong.erp.platform.auth.dto.ProfileResponse;
import com.huagong.erp.platform.auth.dto.ProfileUpdateRequest;
import com.huagong.erp.platform.auth.dto.RefreshTokenRequest;
import com.huagong.erp.platform.auth.dto.UserInfoResponse;
import com.huagong.erp.platform.auth.mfa.dto.MfaCodeRequest;
import com.huagong.erp.platform.auth.mfa.dto.MfaDisableRequest;
import com.huagong.erp.platform.auth.mfa.dto.MfaEnableRequest;
import com.huagong.erp.platform.auth.mfa.dto.MfaRecoveryCodesView;
import com.huagong.erp.platform.auth.mfa.dto.MfaSetupView;
import com.huagong.erp.platform.auth.mfa.dto.MfaStatusView;
import com.huagong.erp.platform.auth.mfa.dto.MfaVerifyRequest;
import com.huagong.erp.platform.auth.mfa.service.MfaService;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final MfaService mfaService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String ip = clientIp(httpRequest);
        String ua = httpRequest.getHeader(HttpHeaders.USER_AGENT);
        return Result.success(authService.login(request, ip, ua));
    }

    @PostMapping("/mfa/verify")
    public Result<LoginResponse> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request, HttpServletRequest httpRequest) {
        String ip = clientIp(httpRequest);
        String ua = httpRequest.getHeader(HttpHeaders.USER_AGENT);
        return Result.success(authService.verifyMfa(request, ip, ua));
    }

    @GetMapping("/mfa")
    public Result<MfaStatusView> mfaStatus(@AuthenticationPrincipal LoginUser user) {
        return Result.success(mfaService.status(requireUser(user).id()));
    }

    @PostMapping("/mfa/setup")
    public Result<MfaSetupView> setupMfa(@AuthenticationPrincipal LoginUser user) {
        LoginUser current = requireUser(user);
        return Result.success(mfaService.beginSetup(current.id(), current.username()));
    }

    @PostMapping("/mfa/enable")
    public Result<MfaRecoveryCodesView> enableMfa(
            @AuthenticationPrincipal LoginUser user, @Valid @RequestBody MfaEnableRequest request) {
        return Result.success(new MfaRecoveryCodesView(
                mfaService.enable(requireUser(user).id(), request.password(), request.code())));
    }

    @PostMapping("/mfa/disable")
    public Result<Void> disableMfa(
            @AuthenticationPrincipal LoginUser user, @Valid @RequestBody MfaDisableRequest request) {
        mfaService.disable(requireUser(user).id(), request.password(), request.code());
        return Result.success();
    }

    @PostMapping("/mfa/recovery-codes")
    public Result<MfaRecoveryCodesView> regenerateRecoveryCodes(
            @AuthenticationPrincipal LoginUser user, @Valid @RequestBody MfaCodeRequest request) {
        return Result.success(new MfaRecoveryCodesView(
                mfaService.regenerateRecoveryCodes(requireUser(user).id(), request.code())));
    }

    @PostMapping("/refreshToken")
    public Result<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return Result.success(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public Result<Void> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) RefreshTokenRequest request) {
        String accessToken = bearer(authorization);
        String refreshToken = request == null ? null : request.refreshToken();
        authService.logout(accessToken, refreshToken);
        return Result.success();
    }

    @GetMapping("/getUserInfo")
    public Result<UserInfoResponse> getUserInfo(@AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(authService.getUserInfo(user.id()));
    }

    @GetMapping("/profile")
    public Result<ProfileResponse> profile(@AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(authService.profile(user.id()));
    }

    @PutMapping("/profile")
    @AuditLog(module = "profile", action = "update")
    public Result<ProfileResponse> updateProfile(
            @Valid @RequestBody ProfileUpdateRequest request,
            @AuthenticationPrincipal LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return Result.success(authService.updateProfile(user.id(), request));
    }

    @PutMapping("/password")
    public Result<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal LoginUser user,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        authService.changePassword(user.id(), request, bearer(authorization));
        return Result.success();
    }

    private static LoginUser requireUser(LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return user;
    }

    private static String bearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7);
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
