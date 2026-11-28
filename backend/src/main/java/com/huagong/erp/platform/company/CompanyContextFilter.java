package com.huagong.erp.platform.company;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class CompanyContextFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Company-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String value = request.getHeader(HEADER);
        try {
            if (StringUtils.hasText(value)) {
                try {
                    CompanyContext.set(Long.valueOf(value.trim()));
                } catch (NumberFormatException ignored) {
                    CompanyContext.clear();
                }
            } else {
                CompanyContext.clear();
            }
            filterChain.doFilter(request, response);
        } finally {
            CompanyContext.clear();
        }
    }
}
