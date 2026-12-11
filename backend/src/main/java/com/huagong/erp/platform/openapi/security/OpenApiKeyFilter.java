package com.huagong.erp.platform.openapi.security;

import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.openapi.service.ApiKeyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class OpenApiKeyFilter extends OncePerRequestFilter {

    private static final int LIMIT_PER_MINUTE = 120;

    private final ApiKeyService apiKeyService;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!request.getRequestURI().startsWith("/api/open/")) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            ApiKeyPrincipal principal = apiKeyService.authenticate(
                    request.getHeader("X-Api-Key"), request.getHeader("X-Api-Secret"));
            rateLimit(principal.accessKey());
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, List.of());
            SecurityContextHolder.getContext().setAuthentication(authentication);
            filterChain.doFilter(request, response);
        } catch (BizException e) {
            write(response, Result.fail(e.getCode(), e.getMessage()));
        } finally {
            com.huagong.erp.common.tenant.TenantContext.clear();
        }
    }

    private void rateLimit(String accessKey) {
        try {
            String key = "openapi:rate:" + accessKey;
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(1));
            }
            if (count != null && count > LIMIT_PER_MINUTE) {
                throw new BizException(ErrorCode.CONFLICT, "请求过于频繁，请稍后再试");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("open api rate limit unavailable: {}", e.getMessage());
        }
    }

    private void write(HttpServletResponse response, Result<?> body) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
        response.getWriter().flush();
    }
}
