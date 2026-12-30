package com.huagong.erp.common.idempotency;

import tools.jackson.databind.ObjectMapper;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Rejects duplicate mutating requests carrying the same Idempotency-Key within
 * the configured TTL. The key is released when the request fails so clients can
 * retry after correcting the payload.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";

    private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public IdempotencyFilter(IdempotencyService idempotencyService, ObjectMapper objectMapper) {
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod().toUpperCase(Locale.ROOT);
        String path = request.getRequestURI();
        return !MUTATING.contains(method)
                || !path.startsWith("/api/v1/")
                || path.startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        if (!StringUtils.hasText(key)) {
            chain.doFilter(request, response);
            return;
        }
        if (key.length() > 128) {
            write(response, Result.fail(ErrorCode.BAD_REQUEST, "Idempotency-Key 长度不能超过 128"));
            return;
        }
        LoginUser user = CurrentUser.get();
        String scoped = (user == null ? "anon" : String.valueOf(user.id())) + ":" + key;
        if (!idempotencyService.acquire(scoped)) {
            if (idempotencyService.isCompleted(scoped)) {
                // Original request already committed but the client (or offline queue) never saw the
                // response: answer success without re-executing so the client can dequeue safely.
                write(response, Result.success());
            } else {
                write(response, Result.fail(ErrorCode.CONFLICT, "请求正在处理中，请勿重复提交"));
            }
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapper);
            String body = new String(wrapper.getContentAsByteArray(), StandardCharsets.UTF_8);
            if (body.contains("\"code\":\"0000\"")) {
                idempotencyService.complete(scoped);
            } else {
                idempotencyService.release(scoped);
            }
            wrapper.copyBodyToResponse();
        } catch (ServletException | IOException | RuntimeException ex) {
            idempotencyService.release(scoped);
            throw ex;
        }
    }

    private void write(HttpServletResponse response, Result<?> body) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
