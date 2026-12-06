package com.huagong.erp.hr;

import com.huagong.erp.common.api.ApiResult;
import com.huagong.erp.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/hr")
public class HrController {

    private final HrService service;

    public HrController(HrService service) {
        this.service = service;
    }

    @GetMapping("/employees")
    public ApiResult<PageResult<HrDtos.EmployeeView>> employees(@Valid HrQuery query) {
        return ApiResult.success(service.employees(query));
    }

    @PostMapping("/employees")
    public ApiResult<String> createEmployee(
            @Valid @RequestBody HrDtos.EmployeeRequest request) {
        return ApiResult.success(String.valueOf(service.createEmployee(request)));
    }

    @PutMapping("/employees/{id}")
    public ApiResult<Void> updateEmployee(
            @PathVariable long id, @Valid @RequestBody HrDtos.EmployeeRequest request) {
        service.updateEmployee(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/employees/{id}")
    public ApiResult<Void> deleteEmployee(@PathVariable long id) {
        service.deleteEmployee(id);
        return ApiResult.success();
    }

    @GetMapping("/employees/{id}/contracts")
    public ApiResult<List<HrDtos.ContractView>> contracts(@PathVariable long id) {
        return ApiResult.success(service.contracts(id));
    }

    @PostMapping("/employees/{id}/contracts")
    public ApiResult<String> createContract(
            @PathVariable long id, @Valid @RequestBody HrDtos.ContractRequest request) {
        return ApiResult.success(String.valueOf(service.createContract(id, request)));
    }

    @DeleteMapping("/employees/{id}/contracts/{contractId}")
    public ApiResult<Void> deleteContract(@PathVariable long id,
                                          @PathVariable long contractId) {
        service.deleteContract(id, contractId);
        return ApiResult.success();
    }

    @GetMapping("/employees/{id}/changes")
    public ApiResult<List<HrDtos.ChangeView>> changes(@PathVariable long id) {
        return ApiResult.success(service.changes(id));
    }

    @PostMapping("/employees/{id}/changes")
    public ApiResult<String> createChange(
            @PathVariable long id, @Valid @RequestBody HrDtos.ChangeRequest request) {
        return ApiResult.success(String.valueOf(service.createChange(id, request)));
    }

    @GetMapping("/leave-types")
    public ApiResult<List<HrDtos.LeaveTypeView>> leaveTypes() {
        return ApiResult.success(service.leaveTypes());
    }

    @PostMapping("/leave-types")
    public ApiResult<String> createLeaveType(
            @Valid @RequestBody HrDtos.LeaveTypeRequest request) {
        return ApiResult.success(String.valueOf(service.createLeaveType(request)));
    }

    @PutMapping("/leave-types/{id}")
    public ApiResult<Void> updateLeaveType(
            @PathVariable long id, @Valid @RequestBody HrDtos.LeaveTypeRequest request) {
        service.updateLeaveType(id, request);
        return ApiResult.success();
    }

    @DeleteMapping("/leave-types/{id}")
    public ApiResult<Void> deleteLeaveType(@PathVariable long id) {
        service.deleteLeaveType(id);
        return ApiResult.success();
    }

    @GetMapping("/leave")
    public ApiResult<PageResult<HrDtos.LeaveView>> leaves(@Valid HrQuery query) {
        return ApiResult.success(service.leaves(query));
    }

    @PostMapping("/leave")
    public ApiResult<String> createLeave(@Valid @RequestBody HrDtos.LeaveRequest request) {
        return ApiResult.success(String.valueOf(service.createLeave(request)));
    }

    @PostMapping("/leave/{id}/approve")
    public ApiResult<Void> approveLeave(@PathVariable long id) {
        service.approveLeave(id);
        return ApiResult.success();
    }

    @PostMapping("/leave/{id}/reject")
    public ApiResult<Void> rejectLeave(@PathVariable long id) {
        service.rejectLeave(id);
        return ApiResult.success();
    }

    @PostMapping("/leave/{id}/cancel")
    public ApiResult<Void> cancelLeave(@PathVariable long id) {
        service.cancelLeave(id);
        return ApiResult.success();
    }

    @GetMapping("/attendance")
    public ApiResult<PageResult<HrDtos.AttendanceView>> attendance(@Valid HrQuery query) {
        return ApiResult.success(service.attendance(query));
    }

    @PostMapping("/attendance")
    public ApiResult<String> saveAttendance(
            @Valid @RequestBody HrDtos.AttendanceRequest request) {
        return ApiResult.success(String.valueOf(service.saveAttendance(request)));
    }

    @DeleteMapping("/attendance/{id}")
    public ApiResult<Void> deleteAttendance(@PathVariable long id) {
        service.deleteAttendance(id);
        return ApiResult.success();
    }
}
