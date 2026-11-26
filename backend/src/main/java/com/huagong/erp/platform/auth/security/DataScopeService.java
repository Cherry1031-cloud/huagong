package com.huagong.erp.platform.auth.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.huagong.erp.platform.dept.service.DeptScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Set;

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
