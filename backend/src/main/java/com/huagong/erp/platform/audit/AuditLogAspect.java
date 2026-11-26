package com.huagong.erp.platform.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.huagong.erp.platform.audit.service.AuditLogService;
import com.huagong.erp.platform.auth.security.CurrentUser;
import com.huagong.erp.platform.auth.security.LoginUser;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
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
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Aspect
@Component
@Order(2)
@RequiredArgsConstructor
public class AuditLogAspect {

    private static final int MAX_JSON_LENGTH = 4000;

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    @Around("@annotation(com.huagong.erp.platform.audit.AuditLog)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        AuditLog annotation = resolve(joinPoint);
        if (annotation == null) {
            return joinPoint.proceed();
        }

        Object result = null;
        Throwable error = null;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable ex) {
            error = ex;
            throw ex;
        } finally {
            save(joinPoint, annotation, result, error);
        }
    }

    private AuditLog resolve(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        return signature.getMethod().getAnnotation(AuditLog.class);
    }

    private void save(ProceedingJoinPoint joinPoint, AuditLog annotation, Object result, Throwable error) {
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            HttpServletRequest request = attributes == null ? null : attributes.getRequest();
            String path = request == null ? null : request.getRequestURI();
            String method = request == null ? null : request.getMethod();
            String targetId = targetId(path);

            String before = sanitize(Arrays.stream(joinPoint.getArgs())
                    .filter(AuditLogAspect::loggable)
                    .toArray());
            String after = error == null
                    ? sanitize(result)
                    : sanitize(Map.of("error", error.getMessage() == null
                            ? error.getClass().getSimpleName()
                            : error.getMessage()));

            LoginUser user = CurrentUser.get();
            auditLogService.record(
                    annotation.module(),
                    annotation.action(),
                    method,
                    path,
                    targetId,
                    before,
                    after,
                    user == null ? null : user.id(),
                    user == null ? null : user.username(),
                    clientIp(request),
                    request == null ? null : request.getHeader(HttpHeaders.USER_AGENT));
        } catch (Exception ex) {
            log.warn("failed to record audit log", ex);
        }
    }

    private static boolean loggable(Object arg) {
        return !(arg instanceof ServletRequest)
                && !(arg instanceof ServletResponse)
                && !(arg instanceof MultipartFile)
                && !(arg instanceof BindingResult)
                && !(arg instanceof InputStream)
                && !(arg instanceof OutputStream);
    }

    private String sanitize(Object value) {
        if (value == null) {
            return null;
        }
        try {
            JsonNode node = objectMapper.valueToTree(value);
            mask(node);
            String json = objectMapper.writeValueAsString(node);
            return json.length() > MAX_JSON_LENGTH ? json.substring(0, MAX_JSON_LENGTH) : json;
        } catch (Exception ex) {
            log.debug("audit payload not serializable: {}", ex.getMessage());
            return null;
        }
    }

    private void mask(JsonNode node) {
        if (node instanceof ObjectNode object) {
            List<String> names = new ArrayList<>();
            object.fieldNames().forEachRemaining(names::add);
            for (String name : names) {
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.contains("password") || lower.contains("token") || lower.contains("secret")) {
                    object.put(name, "***");
                } else {
                    mask(object.get(name));
                }
            }
        } else if (node instanceof ArrayNode array) {
            array.forEach(this::mask);
        }
    }

    private static String targetId(String path) {
        if (path == null) {
            return null;
        }
        String[] parts = path.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].matches("\\d+")) {
                return parts[i];
            }
        }
        return null;
    }

    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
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
