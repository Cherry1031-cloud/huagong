package com.huagong.erp.platform.auth.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.huagong.erp.platform.dept.service.DeptScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Applies the current user's data scope to a query wrapper. Business services
 * use this for tables with owner/dept columns.
 */
@Service
@RequiredArgsConstructor
public class DataScopeService {

    private final DeptScopeService deptScopeService;

    public <T> void apply(LambdaQueryWrapper<T> wrapper,
                          SFunction<T, ?> deptColumn,
                          SFunction<T, ?> ownerColumn) {
        LoginUser user = CurrentUser.require();
        DataScopeType scope = user.dataScope() == null ? DataScopeType.SELF : user.dataScope();

        switch (scope) {
            case ALL -> {
                // no restriction
            }
            case DEPT -> {
                if (user.deptId() == null) {
                    noRows(wrapper);
                } else {
                    wrapper.eq(deptColumn, user.deptId());
                }
            }
            case DEPT_AND_CHILD -> {
                Set<Long> deptIds = deptScopeService.descendantIds(user.deptId());
                inOrNone(wrapper, deptColumn, deptIds);
            }
            case SELF -> {
                if (user.id() == null) {
                    noRows(wrapper);
                } else {
                    wrapper.eq(ownerColumn, user.id());
                }
            }
            case CUSTOM -> inOrNone(wrapper, deptColumn, user.customDeptIds());
        }
    }

    /**
     * Validates a single already-loaded record against the current user's data
     * scope. Used by detail/update/delete paths that cannot build a wrapper.
     */
    public void assertCanAccess(Long deptId, Long ownerId) {
        LoginUser user = CurrentUser.require();
        DataScopeType scope = user.dataScope() == null ? DataScopeType.SELF : user.dataScope();
        boolean allowed = switch (scope) {
            case ALL -> true;
            case DEPT -> user.deptId() != null && user.deptId().equals(deptId);
            case DEPT_AND_CHILD -> deptId != null
                    && deptScopeService.descendantIds(user.deptId()).contains(deptId);
            case SELF -> ownerId != null && ownerId.equals(user.id());
            case CUSTOM -> deptId != null && user.customDeptIds() != null
                    && user.customDeptIds().contains(deptId);
        };
        if (!allowed) {
            throw new com.huagong.erp.common.exception.BizException(
                    com.huagong.erp.common.exception.ErrorCode.FORBIDDEN, "无权访问该数据");
        }
    }

    /**
     * SQL predicate for raw/joined queries. Column names must come from a fixed
     * whitelist, never from request input. Returns {@code null} for ALL.
     */
    public String conditionSql(String deptColumn, String ownerColumn) {
        LoginUser user = CurrentUser.require();
        DataScopeType scope = user.dataScope() == null ? DataScopeType.SELF : user.dataScope();
        return switch (scope) {
            case ALL -> null;
            case SELF -> ownerColumn + " = " + user.id();
            case DEPT -> user.deptId() == null ? "1 = 0" : deptColumn + " = " + user.deptId();
            case DEPT_AND_CHILD -> {
                Set<Long> ids = deptScopeService.descendantIds(user.deptId());
                yield ids.isEmpty() ? "1 = 0" : deptColumn + " in ("
                        + ids.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")";
            }
            case CUSTOM -> {
                List<Long> ids = user.customDeptIds();
                yield ids == null || ids.isEmpty() ? "1 = 0" : deptColumn + " in ("
                        + ids.stream().map(String::valueOf).collect(Collectors.joining(",")) + ")";
            }
        };
    }

    private <T> void inOrNone(LambdaQueryWrapper<T> wrapper, SFunction<T, ?> column, Collection<Long> values) {
        List<Long> ids = values == null
                ? List.of()
                : values.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            noRows(wrapper);
        } else {
            wrapper.in(column, ids);
        }
    }

    private <T> void noRows(LambdaQueryWrapper<T> wrapper) {
        wrapper.apply("1 = 0");
    }
}
