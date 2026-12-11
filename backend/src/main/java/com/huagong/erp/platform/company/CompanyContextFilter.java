package com.huagong.erp.platform.company;

import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.company.service.CompanyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Applies the X-Company-Id request header after authentication and verifies the
 * caller may access that company. The filter must run after Spring Security's
 * filter chain (order -100) so the login user is available.
 */
@Component
@Order(-90)
@RequiredArgsConstructor
public class CompanyContextFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Company-Id";

    private final CompanyService companyService;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String value = request.getHeader(HEADER);
        if (!StringUtils.hasText(value)) {
            CompanyContext.clear();
            filterChain.doFilter(request, response);
            return;
        }

        Long companyId;
        try {
            companyId = Long.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            write(response, Result.fail(ErrorCode.BAD_REQUEST, "公司标识不合法"));
            return;
        }

        LoginUser user = CurrentUser.get();
        if (user == null) {
            // Unauthenticated/public requests have no company context.
            CompanyContext.clear();
            filterChain.doFilter(request, response);
            return;
        }

        try {
            companyService.assertAccess(companyId);
        } catch (BizException ex) {
            write(response, Result.fail(ex.getCode(), ex.getMessage()));
            return;
        } catch (org.springframework.security.access.AccessDeniedException ex) {
            write(response, Result.fail(ErrorCode.FORBIDDEN));
            return;
        }

        CompanyContext.set(companyId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            CompanyContext.clear();
        }
    }

    private void write(HttpServletResponse response, Result<?> body) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
