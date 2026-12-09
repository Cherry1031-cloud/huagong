package com.huagong.erp.platform.audit;

import com.huagong.erp.platform.audit.service.AuditLogService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Locale;

/**
 * Uniform audit for exports, downloads and print/PDF rendering. Endpoints that
 * already declare {@link AuditLog} are skipped to avoid duplicate records.
 */
@Slf4j
@Aspect
@Component
@Order(3)
@RequiredArgsConstructor
public class AccessAuditAspect {

    private final AuditLogService auditLogService;

    @Around("execution(public * com.huagong.erp.platform..*Controller.*(..))")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result = joinPoint.proceed();
        try {
            recordIfNeeded(joinPoint);
        } catch (Exception ex) {
            log.warn("failed to record access audit", ex);
        }
        return result;
    }

    private void recordIfNeeded(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        if (signature.getMethod().getAnnotation(AuditLog.class) != null) {
            return;
        }
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = attributes == null ? null : attributes.getRequest();
        if (request == null) {
            return;
        }
        String uri = request.getRequestURI();
        String lower = uri.toLowerCase(Locale.ROOT);
        String module;
        if (lower.contains("/export")) {
            module = "export";
        } else if (lower.contains("/download")) {
            module = "download";
        } else if (lower.contains("/pdf") || lower.contains("/render")) {
            module = "print";
        } else {
            return;
        }
        LoginUser user = CurrentUser.get();
        auditLogService.record(module, signature.getName(), request.getMethod(), uri,
                targetId(uri), null, null,
                user == null ? null : user.id(),
                user == null ? null : user.username(),
                request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }

    private String targetId(String uri) {
        String[] parts = uri.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            if (part.matches("\\d{1,19}")) {
                return part;
            }
            if (!part.isBlank() && !"export".equals(part) && !"pdf".equals(part)
                    && !"download".equals(part)) {
                return part;
            }
        }
        return null;
    }
}
