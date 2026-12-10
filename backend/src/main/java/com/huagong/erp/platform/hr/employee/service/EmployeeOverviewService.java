package com.huagong.erp.platform.hr.employee.service;

import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.tenant.TenantContext;
import com.huagong.erp.platform.hr.employee.dto.EmployeeOverviewView;
import com.huagong.erp.platform.hr.employee.entity.HrEmployee;
import com.huagong.erp.platform.hr.employee.mapper.HrEmployeeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Employee 360: read-only business totals keyed by the employee snapshot that
 * every operational document now carries.
 */
@Service
@RequiredArgsConstructor
public class EmployeeOverviewService {

    private final HrEmployeeMapper employeeMapper;
    private final JdbcTemplate jdbc;

    public EmployeeOverviewView overview(Long employeeId) {
        HrEmployee employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            throw BizException.notFound("员工不存在");
        }
        long tenantId = TenantContext.getOrDefault();
        Long userId = employee.getUserId();
        String deptName = null;
        if (employee.getDeptId() != null) {
            try {
                deptName = jdbc.queryForObject(
                        "SELECT name FROM sys_dept WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL",
                        String.class, tenantId, employee.getDeptId());
            } catch (org.springframework.dao.EmptyResultDataAccessException ignored) {
                deptName = null;
            }
        }
        String username = null;
        if (userId != null) {
            try {
                username = jdbc.queryForObject(
                        "SELECT username FROM sys_user WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL",
                        String.class, tenantId, userId);
            } catch (org.springframework.dao.EmptyResultDataAccessException ignored) {
                username = null;
            }
        }

        return new EmployeeOverviewView(
                employee.getEmployeeNo(),
                employee.getName(),
                deptName,
                username,
                count("crm_customer", "employee_id", tenantId, employeeId),
                count("crm_lead", "employee_id", tenantId, employeeId),
                count("sal_contract", "employee_id", tenantId, employeeId),
                sum("sal_contract", "total_amount", "employee_id", tenantId, employeeId),
                count("sal_quotation", "employee_id", tenantId, employeeId),
                count("sal_delivery", "employee_id", tenantId, employeeId),
                count("sal_return", "employee_id", tenantId, employeeId),
                count("sal_after_sale", "employee_id", tenantId, employeeId),
                sum("sal_receipt_record", "amount", "employee_id", tenantId, employeeId),
                sum("fin_commission", "amount", "employee_id", tenantId, employeeId),
                count("pur_order", "employee_id", tenantId, employeeId),
                count("pur_return", "employee_id", tenantId, employeeId),
                sum("fin_expense", "total_amount", "employee_id", tenantId, employeeId),
                count("sys_approval_instance", "employee_id", tenantId, employeeId),
                count("hr_payroll", "employee_id", tenantId, employeeId)
        );
    }

    private long count(String table, String employeeColumn, long tenantId, long employeeId) {
        Long value = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table
                        + " WHERE tenant_id = ? AND " + employeeColumn + " = ? AND deleted_at IS NULL",
                Long.class, tenantId, employeeId);
        return value == null ? 0 : value;
    }

    private BigDecimal sum(String table, String amountColumn, String employeeColumn,
                           long tenantId, long employeeId) {
        BigDecimal value = jdbc.queryForObject(
                "SELECT COALESCE(SUM(" + amountColumn + "), 0) FROM " + table
                        + " WHERE tenant_id = ? AND " + employeeColumn + " = ? AND deleted_at IS NULL",
                BigDecimal.class, tenantId, employeeId);
        return value == null ? BigDecimal.ZERO : value;
    }
}
