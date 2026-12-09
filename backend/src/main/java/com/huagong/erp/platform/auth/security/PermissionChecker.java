package com.huagong.erp.platform.auth.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Programmatic counterpart of {@link RequiresPermission}, for checks whose
 * permission code is only known at runtime (for example attachment biz types).
 */
public final class PermissionChecker {

    private PermissionChecker() {
    }

    public static boolean has(String permission) {
        LoginUser user = CurrentUser.get();
        if (user == null) {
            return false;
        }
        if (user.roles().contains("R_SUPER")) {
            return true;
        }
        return authorities().contains(permission);
    }

    public static boolean hasAny(String... permissions) {
        LoginUser user = CurrentUser.get();
        if (user == null) {
            return false;
        }
        if (user.roles().contains("R_SUPER")) {
            return true;
        }
        Set<String> granted = authorities();
        for (String permission : permissions) {
            if (granted.contains(permission)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> authorities() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
