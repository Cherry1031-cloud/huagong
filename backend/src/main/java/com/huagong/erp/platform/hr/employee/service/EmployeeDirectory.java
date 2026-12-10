package com.huagong.erp.platform.hr.employee.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Resolves the employee profile linked to a login account. Business records
 * keep user_id for authentication/audit and copy the employee fields as a
 * snapshot so historical attribution does not move when an account is
 * relinked or renamed.
 */
@Service
@RequiredArgsConstructor
public class EmployeeDirectory {

    private final HrEmployeeMapper employeeMapper;

    public EmployeeRef byUser(Long userId) {
        if (userId == null) {
            return null;
        }
        HrEmployee employee = employeeMapper.selectOne(Wrappers.<HrEmployee>lambdaQuery()
                .eq(HrEmployee::getUserId, userId)
                .last("limit 1"));
        return employee == null ? null : toRef(employee);
    }

    public Map<Long, EmployeeRef> byUserIds(Collection<Long> userIds) {
        Map<Long, EmployeeRef> result = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return result;
        }
        employeeMapper.selectList(Wrappers.<HrEmployee>lambdaQuery()
                        .in(HrEmployee::getUserId, userIds))
                .forEach(employee -> result.putIfAbsent(employee.getUserId(), toRef(employee)));
        return result;
    }

    public void fill(EmployeeSnapshot target, Long userId) {
        EmployeeRef employee = byUser(userId);
        target.setEmployeeId(employee == null ? null : employee.id());
        target.setEmployeeNo(employee == null ? null : employee.employeeNo());
        target.setEmployeeName(employee == null ? null : employee.name());
        target.setEmployeeDeptId(employee == null ? null : employee.deptId());
    }

    private static EmployeeRef toRef(HrEmployee employee) {
        return new EmployeeRef(employee.getId(), employee.getEmployeeNo(), employee.getName(), employee.getDeptId());
    }

    public record EmployeeRef(Long id, String employeeNo, String name, Long deptId) {
    }
}
