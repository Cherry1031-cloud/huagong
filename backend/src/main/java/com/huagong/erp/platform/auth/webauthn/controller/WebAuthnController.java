package com.huagong.erp.platform.auth.webauthn.controller;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.platform.auth.dto.LoginResponse;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnCredentialView;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnLoginOptionsRequest;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnLoginRequest;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnOptionsView;
import com.huagong.erp.platform.auth.webauthn.dto.WebAuthnRegisterRequest;
import com.huagong.erp.platform.auth.webauthn.service.WebAuthnService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/webauthn")
@RequiredArgsConstructor
public class WebAuthnController {

    private final WebAuthnService webAuthnService;

    @PostMapping("/register/options")
    public Result<WebAuthnOptionsView> registrationOptions() {
        return Result.success(webAuthnService.registrationOptions());
    }

    @PostMapping("/register")
    public Result<WebAuthnCredentialView> register(@Valid @RequestBody WebAuthnRegisterRequest request) {
        return Result.success(webAuthnService.register(request));
    }

    @PostMapping("/login/options")
    public Result<WebAuthnOptionsView> loginOptions(
            @Valid @RequestBody WebAuthnLoginOptionsRequest request) {
        return Result.success(webAuthnService.loginOptions(request));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(
            @Valid @RequestBody WebAuthnLoginRequest request, HttpServletRequest httpRequest) {
        String ip = clientIp(httpRequest);
        String ua = httpRequest.getHeader(HttpHeaders.USER_AGENT);
        return Result.success(webAuthnService.login(request, ip, ua));
    }

    @GetMapping("/credentials")
    public Result<List<WebAuthnCredentialView>> list() {
        return Result.success(webAuthnService.list());
    }

    @DeleteMapping("/credentials/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        webAuthnService.delete(id);
        return Result.success();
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
