package com.huagong.erp.platform.auth.security;

import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;

/**
 * Effective data scope for the current user. Higher priority wins when a user
 * has several roles: ALL > DEPT_AND_CHILD > DEPT > CUSTOM > SELF.
 */
public enum DataScopeType {

    ALL(50),
    DEPT_AND_CHILD(40),
    DEPT(30),
    CUSTOM(20),
    SELF(10);

    private final int priority;

    DataScopeType(int priority) {
        this.priority = priority;
    }

    public int priority() {
        return priority;
    }

    public static DataScopeType from(String value) {
        if (value == null || value.isBlank()) {
            return SELF;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return SELF;
        }
    }

    public static DataScopeType resolve(Collection<String> values) {
        return values.stream()
                .map(DataScopeType::from)
                .max(Comparator.comparingInt(DataScopeType::priority))
                .orElse(SELF);
    }
}
