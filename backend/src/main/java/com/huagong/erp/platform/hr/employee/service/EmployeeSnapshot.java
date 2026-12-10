package com.huagong.erp.platform.hr.employee.service;

/**
 * Business entities that carry the employee attribution snapshot. The login
 * user remains the technical owner; these fields are the reporting and
 * historical dimension.
 */
public interface EmployeeSnapshot {

    void setEmployeeId(Long employeeId);

    void setEmployeeNo(String employeeNo);

    void setEmployeeName(String employeeName);

    void setEmployeeDeptId(Long employeeDeptId);
}
