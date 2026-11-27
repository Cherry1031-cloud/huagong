package com.huagong.erp.platform.performance.attendance.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingView;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceView;
import com.huagong.erp.platform.performance.attendance.dto.ClockRequest;
import com.huagong.erp.platform.performance.attendance.dto.ClockStatusView;
import com.huagong.erp.platform.performance.attendance.dto.ClockView;
import com.huagong.erp.platform.performance.attendance.dto.HolidayRequest;
import com.huagong.erp.platform.performance.attendance.dto.HolidayView;
import com.huagong.erp.platform.performance.attendance.service.AttendanceAggregateService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceClockService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceSettingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;

import java.util.List;

@RestController
@RequestMapping("/api/v1/hr/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AttendanceSettingService settingService;
    private final AttendanceClockService clockService;
    private final AttendanceAggregateService aggregateService;

    @GetMapping
    @RequiresPermission("hr:attendance:query")
    public Result<PageResult<AttendanceView>> page(@Valid AttendanceQuery query) {
        return Result.success(attendanceService.page(query));
    }

    @PostMapping
    @AuditLog(module = "attendance", action = "create")
    @RequiresPermission("hr:attendance:create")
    public Result<String> create(@Valid @RequestBody AttendanceRequest request) {
        return Result.success(String.valueOf(attendanceService.create(request)));
    }

    @PutMapping("/{id}")
    @AuditLog(module = "attendance", action = "update")
    @RequiresPermission("hr:attendance:update")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody AttendanceRequest request) {
        attendanceService.update(id, request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @AuditLog(module = "attendance", action = "delete")
    @RequiresPermission("hr:attendance:delete")
    public Result<Void> delete(@PathVariable Long id) {
        attendanceService.delete(id);
        return Result.success();
    }

    @GetMapping("/setting")
    @RequiresPermission("hr:attendance:query")
    public Result<AttendanceSettingView> setting() {
        return Result.success(settingService.view());
    }

    @PutMapping("/setting")
    @AuditLog(module = "attendance", action = "setting")
    @RequiresPermission("hr:attendance:update")
    public Result<AttendanceSettingView> updateSetting(@Valid @RequestBody AttendanceSettingRequest request) {
        return Result.success(settingService.update(request));
    }

    @GetMapping("/holidays")
    @RequiresPermission("hr:attendance:query")
    public Result<List<HolidayView>> holidays(@RequestParam(defaultValue = "0") int year) {
        int value = year <= 0 ? java.time.LocalDate.now().getYear() : year;
        return Result.success(settingService.holidays(value));
    }

    @PostMapping("/holidays")
    @AuditLog(module = "attendance", action = "holiday-create")
    @RequiresPermission("hr:attendance:create")
    public Result<String> createHoliday(@Valid @RequestBody HolidayRequest request) {
        return Result.success(String.valueOf(settingService.createHoliday(request)));
    }

    @DeleteMapping("/holidays/{id}")
    @AuditLog(module = "attendance", action = "holiday-delete")
    @RequiresPermission("hr:attendance:delete")
    public Result<Void> deleteHoliday(@PathVariable Long id) {
        settingService.deleteHoliday(id);
        return Result.success();
    }

    @PostMapping("/aggregate")
    @AuditLog(module = "attendance", action = "aggregate")
    @RequiresPermission("hr:attendance:update")
    public Result<Integer> aggregate(@RequestParam String period,
                                     @RequestParam(required = false) Long userId) {
        return Result.success(aggregateService.aggregate(period, userId));
    }

    @GetMapping("/clock/status")
    public Result<ClockStatusView> clockStatus(
            @AuthenticationPrincipal LoginUser user,
            @RequestParam(required = false) String wifiSsid,
            @RequestParam(required = false) String wifiBssid,
            HttpServletRequest request) {
        return Result.success(clockService.status(requireUser(user).id(),
                clientIp(request), wifiSsid, wifiBssid));
    }

    @PostMapping("/clock")
    public Result<ClockView> clock(
            @Valid @RequestBody ClockRequest body,
            @AuthenticationPrincipal LoginUser user,
            HttpServletRequest request) {
        return Result.success(clockService.clock(requireUser(user).id(), body, clientIp(request)));
    }

    @GetMapping("/clocks/mine")
    public Result<List<ClockView>> myClocks(
            @AuthenticationPrincipal LoginUser user,
            @RequestParam(required = false) String month) {
        return Result.success(clockService.myClocks(requireUser(user).id(), month));
    }

    private static LoginUser requireUser(LoginUser user) {
        if (user == null) {
            throw new BizException(ErrorCode.LOGOUT);
        }
        return user;
    }

    private static String clientIp(HttpServletRequest request) {
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
