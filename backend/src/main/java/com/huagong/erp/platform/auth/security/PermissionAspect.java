package com.huagong.erp.platform.auth.security;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Aspect
@Component
@Order(1)
public class PermissionAspect {

    private static final String SUPER_ROLE = "R_SUPER";

    @Around("@annotation(com.huagong.erp.platform.auth.security.RequiresPermission) "
            + "|| @within(com.huagong.erp.platform.auth.security.RequiresPermission)")
    public Object check(ProceedingJoinPoint joinPoint) throws Throwable {
        RequiresPermission permission = resolvePermission(joinPoint);
        if (permission == null) {
            return joinPoint.proceed();
        }

        LoginUser user = CurrentUser.get();
        if (user == null) {
            throw new AccessDeniedException("未登录");
        }
        if (user.roles().contains(SUPER_ROLE)) {
            return joinPoint.proceed();
        }

        Set<String> granted = grantedPermissions();
        for (String required : permission.value()) {
            if (granted.contains(required)) {
                return joinPoint.proceed();
            }
        }
        throw new AccessDeniedException("缺少权限：" + String.join(",", permission.value()));
    }

    private RequiresPermission resolvePermission(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        RequiresPermission permission = signature.getMethod().getAnnotation(RequiresPermission.class);
        if (permission == null && joinPoint.getTarget() != null) {
            permission = joinPoint.getTarget().getClass().getAnnotation(RequiresPermission.class);
        }
        return permission;
    }

    private Set<String> grantedPermissions() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
