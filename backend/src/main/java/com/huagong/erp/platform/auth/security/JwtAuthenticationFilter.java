package com.huagong.erp.platform.auth.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.auth.mfa.entity.SysUserMfa;
import com.huagong.erp.platform.auth.mfa.mapper.SysUserMfaMapper;
import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import com.huagong.erp.platform.tenant.entity.SysTenant;
import com.huagong.erp.platform.tenant.mapper.SysTenantMapper;
import com.huagong.erp.platform.user.entity.SysUser;
import com.huagong.erp.platform.user.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtService jwtService;
    private final TokenBlacklistService blacklistService;
    private final SysUserMapper userMapper;
    private final LoginUserService loginUserService;
    private final SysMenuMapper menuMapper;
    private final SysTenantMapper tenantMapper;
    private final SysUserMfaMapper mfaMapper;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER)) {
            chain.doFilter(request, response);
            return;
        }

        Claims claims;
        try {
            claims = jwtService.parse(header.substring(BEARER.length()));
        } catch (ExpiredJwtException ex) {
            writeJson(response, Result.fail(ErrorCode.TOKEN_EXPIRED));
            return;
        } catch (JwtException | IllegalArgumentException ex) {
            writeJson(response, Result.fail(ErrorCode.LOGOUT));
            return;
        }

        if (!JwtService.TYPE_ACCESS.equals(claims.get("type", String.class))
                || blacklistService.isBlacklisted(claims.getId())) {
            writeJson(response, Result.fail(ErrorCode.LOGOUT));
            return;
        }

        Object tenantClaim = claims.get("tenantId");
        TenantContext.set(tenantClaim instanceof Number number
                ? number.longValue() : TenantContext.DEFAULT_TENANT_ID);
        try {
        SysTenant tenant = tenantMapper.selectById(TenantContext.get());
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())
                || (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(java.time.LocalDate.now()))) {
            writeJson(response, Result.fail(ErrorCode.LOGOUT));
            return;
        }
        Long userId = Long.valueOf(claims.getSubject());
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            writeJson(response, Result.fail(ErrorCode.LOGOUT));
            return;
        }

        if (Integer.valueOf(1).equals(tenant.getRequireMfa())
                && !mfaEnrolled(userId)
                && !isMfaEnrollmentPath(request.getRequestURI())) {
            writeJson(response, Result.fail(ErrorCode.MFA_REQUIRED));
            return;
        }

        if (Integer.valueOf(1).equals(user.getMustChangePassword())
                && !isMfaEnrollmentPath(request.getRequestURI())) {
            writeJson(response, Result.fail(ErrorCode.MUST_CHANGE_PASSWORD));
            return;
        }

        List<SimpleGrantedAuthority> authorities = menuMapper.selectPermissionsByUserId(userId).stream()
                .map(SimpleGrantedAuthority::new)
                .toList();

        LoginUser principal = loginUserService.build(user);
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);

        chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private boolean mfaEnrolled(Long userId) {
        Long count = mfaMapper.selectCount(Wrappers.<SysUserMfa>lambdaQuery()
                .eq(SysUserMfa::getUserId, userId)
                .eq(SysUserMfa::getEnabled, 1));
        return count != null && count > 0;
    }

    private static boolean isMfaEnrollmentPath(String uri) {
        return uri.startsWith("/api/v1/auth/")
                || uri.startsWith("/api/v1/route/")
                || uri.startsWith("/api/v1/public/");
    }

    private void writeJson(HttpServletResponse response, Result<?> body) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
