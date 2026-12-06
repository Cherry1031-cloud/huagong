package com.huagong.erp.common.tenant;

import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.ErrorCodes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Builds TenantContext from headers set by the gateway. `/api/**` requires a
 * tenant id; `/internal/**` may omit it and let the controller decide.
 * Actuator paths are skipped so probes do not need tenant headers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class TenantContextFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    public TenantContextFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String rawTenant = request.getHeader(TenantHeaders.TENANT_ID);
        boolean required = request.getRequestURI().startsWith("/api/");
        if (rawTenant == null || rawTenant.isBlank()) {
            if (required) {
                writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                        ErrorCodes.UNAUTHORIZED, "缺少租户上下文");
                return;
            }
        } else {
            try {
                TenantContext.set(new TenantContext.TenantIdentity(
                        parseLong(rawTenant, "租户"),
                        request.getHeader(TenantHeaders.TENANT_CODE),
                        request.getHeader(TenantHeaders.ISOLATION),
                        parseLong(request.getHeader(TenantHeaders.USER_ID), "用户"),
                        roles(request.getHeader(TenantHeaders.ROLES))));
            } catch (com.huagong.erp.common.api.BizException ex) {
                writeError(response, HttpServletResponse.SC_BAD_REQUEST, ex.code(), ex.getMessage());
                return;
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private static long parseLong(String value, String label) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw com.huagong.erp.common.api.BizException.badRequest("非法的" + label + "标识");
        }
    }

    private static List<String> roles(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(v -> !v.isBlank()).toList();
    }

    private void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ApiResult.fail(code, message));
    }
}
