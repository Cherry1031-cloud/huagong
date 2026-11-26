package com.huagong.erp.platform.auth.security;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Builds a SQL predicate for a data scope. Only numeric ids are inlined, and
 * column names must match a strict identifier pattern.
 */
public final class DataScopeCondition {

    private static final Pattern COLUMN = Pattern.compile("[A-Za-z_][A-Za-z0-9_.]*");

    private DataScopeCondition() {
    }

    public static String build(LoginUser user, String deptColumn, String ownerColumn,
                               Collection<Long> descendantDeptIds) {
        if (user == null) {
            return "1 = 0";
        }
        DataScopeType scope = user.dataScope() == null ? DataScopeType.SELF : user.dataScope();
        return switch (scope) {
            case ALL -> "";
            case DEPT -> equals(deptColumn, user.deptId());
            case DEPT_AND_CHILD -> in(deptColumn,
                    descendantDeptIds == null || descendantDeptIds.isEmpty()
                            ? List.of(user.deptId())
                            : descendantDeptIds);
            case SELF -> equals(ownerColumn, user.id());
            case CUSTOM -> in(deptColumn, user.customDeptIds());
        };
    }

    private static String equals(String column, Long value) {
        if (value == null) {
            return "1 = 0";
        }
        return checkedColumn(column) + " = " + value;
    }

    private static String in(String column, Collection<Long> ids) {
        if (ids == null) {
            return "1 = 0";
        }
        String values = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(", "));
        if (values.isEmpty()) {
            return "1 = 0";
        }
        return checkedColumn(column) + " in (" + values + ")";
    }

    private static String checkedColumn(String column) {
        if (column == null || !COLUMN.matcher(column).matches()) {
            throw new IllegalArgumentException("invalid data scope column: " + column);
        }
        return column;
    }
}
