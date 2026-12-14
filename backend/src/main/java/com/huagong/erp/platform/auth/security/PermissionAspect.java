package com.huagong.erp.platform.auth.security;

import com.huagong.erp.platform.menu.mapper.SysMenuMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Aspect
@Component
@Order(1)
@RequiredArgsConstructor
public class PermissionAspect {

    private static final String SUPER_ROLE = "R_SUPER";

    private final SysMenuMapper menuMapper;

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

        // Safety net: the JWT filter and login response both derive authorities
        // from the same menu tables. If the request context missed them, re-read
        // the user's live permissions before rejecting a valid role grant.
        List<String> live = menuMapper.selectPermissionsByUserId(user.id());
        if (Arrays.stream(permission.value()).anyMatch(live::contains)) {
            log.warn("authorities missing in request context; DB grants permission user={} required={}",
                    user.username(), String.join(",", permission.value()));
            return joinPoint.proceed();
        }
        log.warn("permission denied user={} required={} authorities={} db={}",
                user.username(), String.join(",", permission.value()), granted, live);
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
