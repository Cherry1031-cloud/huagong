package com.huagong.erp.platform.performance.attendance.controller;

import com.huagong.erp.common.api.PageResult;
import com.huagong.erp.common.api.Result;
import com.huagong.erp.common.exception.BizException;
import com.huagong.erp.common.exception.ErrorCode;
import com.huagong.erp.platform.audit.AuditLog;
import com.huagong.erp.platform.auth.security.LoginUser;
import com.huagong.erp.platform.auth.security.RequiresPermission;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceApplyView;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceDayView;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceQuery;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceReportRow;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingRequest;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceSettingView;
import com.huagong.erp.platform.performance.attendance.dto.AttendanceView;
import com.huagong.erp.platform.performance.attendance.dto.ClockRequest;
import com.huagong.erp.platform.performance.attendance.dto.ClockStatusView;
import com.huagong.erp.platform.performance.attendance.dto.ClockView;
import com.huagong.erp.platform.performance.attendance.dto.GroupRequest;
import com.huagong.erp.platform.performance.attendance.dto.GroupView;
import com.huagong.erp.platform.performance.attendance.dto.HolidayRequest;
import com.huagong.erp.platform.performance.attendance.dto.HolidayView;
import com.huagong.erp.platform.performance.attendance.dto.MineSummaryView;
import com.huagong.erp.platform.performance.attendance.dto.ShiftRequest;
import com.huagong.erp.platform.performance.attendance.dto.ShiftView;
import com.huagong.erp.platform.performance.attendance.service.AttendanceAggregateService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceApplyService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceClockService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceGroupService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceReportService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceService;
import com.huagong.erp.platform.performance.attendance.service.AttendanceSettingService;
import com.huagong.erp.platform.performance.attendance.service.ShiftService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/hr/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AttendanceSettingService settingService;
    private final AttendanceClockService clockService;
    private final AttendanceAggregateService aggregateService;
    private final AttendanceGroupService groupService;
    private final ShiftService shiftService;
    private final AttendanceReportService reportService;
    private final AttendanceApplyService applyService;
    private final com.huagong.erp.platform.performance.attendance.service.AttendanceDayService dayService;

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

    // ---- Shifts ----

    @GetMapping("/shifts")
    @RequiresPermission("hr:attendance:query")
    public Result<List<ShiftView>> shifts() {
        return Result.success(shiftService.list());
    }

    @PostMapping("/shifts")
    @AuditLog(module = "attendance", action = "shift-create")
    @RequiresPermission("hr:attendance:create")
    public Result<ShiftView> createShift(@Valid @RequestBody ShiftRequest request) {
        return Result.success(shiftService.create(request));
    }

    @PutMapping("/shifts/{id}")
    @AuditLog(module = "attendance", action = "shift-update")
    @RequiresPermission("hr:attendance:update")
    public Result<ShiftView> updateShift(@PathVariable Long id, @Valid @RequestBody ShiftRequest request) {
        return Result.success(shiftService.update(id, request));
    }

    @DeleteMapping("/shifts/{id}")
    @AuditLog(module = "attendance", action = "shift-delete")
    @RequiresPermission("hr:attendance:delete")
    public Result<Void> deleteShift(@PathVariable Long id) {
        shiftService.delete(id);
        return Result.success();
    }

    // ---- Attendance groups ----

    @GetMapping("/groups")
    @RequiresPermission("hr:attendance:query")
    public Result<List<GroupView>> groups() {
        return Result.success(groupService.list());
    }

    @PostMapping("/groups")
    @AuditLog(module = "attendance", action = "group-create")
    @RequiresPermission("hr:attendance:create")
    public Result<GroupView> createGroup(@Valid @RequestBody GroupRequest request) {
        return Result.success(groupService.create(request));
    }

    @PutMapping("/groups/{id}")
    @AuditLog(module = "attendance", action = "group-update")
    @RequiresPermission("hr:attendance:update")
    public Result<GroupView> updateGroup(@PathVariable Long id, @Valid @RequestBody GroupRequest request) {
        return Result.success(groupService.update(id, request));
    }

    @DeleteMapping("/groups/{id}")
    @AuditLog(module = "attendance", action = "group-delete")
    @RequiresPermission("hr:attendance:delete")
    public Result<Void> deleteGroup(@PathVariable Long id) {
        groupService.delete(id);
        return Result.success();
    }

    // ---- Reports ----

    @GetMapping("/report")
    @RequiresPermission("hr:attendance:query")
    public Result<PageResult<AttendanceReportRow>> report(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        return Result.success(reportService.report(period, keyword, userId, current, size));
    }

    @GetMapping("/report/detail")
    @RequiresPermission("hr:attendance:query")
    public Result<List<AttendanceDayView>> reportDetail(
            @RequestParam Long userId,
            @RequestParam(required = false) String period) {
        return Result.success(reportService.detail(userId, period));
    }

    @PostMapping("/recalculate")
    @AuditLog(module = "attendance", action = "recalculate")
    @RequiresPermission("hr:attendance:update")
    public Result<Integer> recalculate(@RequestParam String period,
                                       @RequestParam(required = false) Long userId) {
        return Result.success(reportService.recalculateAll(period, userId));
    }

    // ---- Employee self-service ----

    @GetMapping("/mine/summary")
    public Result<MineSummaryView> mineSummary(@AuthenticationPrincipal LoginUser user,
                                               @RequestParam(required = false) String month) {
        return Result.success(reportService.mineSummary(requireUser(user).id(), month));
    }

    @GetMapping("/mine/calendar")
    public Result<List<AttendanceDayView>> mineCalendar(@AuthenticationPrincipal LoginUser user,
                                                        @RequestParam(required = false) String month) {
        return Result.success(reportService.mineCalendar(requireUser(user).id(), month));
    }

    @GetMapping("/applies/my")
    public Result<PageResult<AttendanceApplyView>> myApplies(
            @Valid AttendanceApplyQuery query,
            @AuthenticationPrincipal LoginUser user) {
        return Result.success(applyService.myPage(requireUser(user).id(), query));
    }

    @PostMapping("/applies")
    public Result<AttendanceApplyView> submitApply(
            @Valid @RequestBody AttendanceApplyRequest body,
            @AuthenticationPrincipal LoginUser user) {
        return Result.success(applyService.submit(requireUser(user).id(), body));
    }

    @PostMapping("/applies/{id}/cancel")
    @AuditLog(module = "attendance", action = "apply-cancel")
    public Result<Void> cancelApply(@PathVariable Long id, @AuthenticationPrincipal LoginUser user) {
        applyService.cancel(requireUser(user).id(), id);
        return Result.success();
    }

    @GetMapping("/applies")
    @RequiresPermission("hr:attendance:query")
    public Result<PageResult<AttendanceApplyView>> applies(@Valid AttendanceApplyQuery query) {
        return Result.success(applyService.adminPage(query));
    }

    @PostMapping("/applies/{id}/approve")
    @AuditLog(module = "attendance", action = "apply-approve")
    @RequiresPermission("approval:act")
    public Result<Void> approveApply(@PathVariable Long id,
                                     @RequestBody(required = false) java.util.Map<String, Object> body) {
        applyService.decideApply(id, true, body == null ? null : (String) body.get("comment"));
        return Result.success();
    }

    @PostMapping("/applies/{id}/reject")
    @AuditLog(module = "attendance", action = "apply-reject")
    @RequiresPermission("approval:act")
    public Result<Void> rejectApply(@PathVariable Long id,
                                    @RequestBody(required = false) java.util.Map<String, Object> body) {
        applyService.decideApply(id, false, body == null ? null : (String) body.get("comment"));
        return Result.success();
    }

    /** Admin manual adjustment on a daily attendance result row. */
    @PutMapping("/days/adjust")
    @AuditLog(module = "attendance", action = "day-adjust")
    @RequiresPermission("hr:attendance:update")
    public Result<Void> adjustDay(@Valid @RequestBody com.huagong.erp.platform.performance.attendance.dto.AttendanceDayAdjustRequest request) {
        dayService.adjustDay(request);
        return Result.success();
    }

    // ---- Mobile punch ----

    @GetMapping("/clock/status")
    public Result<ClockStatusView> clockStatus(
            @AuthenticationPrincipal LoginUser user,
            @RequestParam(required = false) String wifiSsid,
            @RequestParam(required = false) String wifiBssid,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            HttpServletRequest request) {
        return Result.success(clockService.status(requireUser(user).id(),
                clientIp(request), wifiSsid, wifiBssid, latitude, longitude));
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

    static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            // Walk from the proxy-nearest end and skip trusted private proxies; X-Real-IP may
            // have been overwritten by an inner nginx container.
            String[] parts = forwarded.split(",");
            String firstNonBlank = null;
            for (int i = parts.length - 1; i >= 0; i--) {
                String value = parts[i].trim();
                if (!StringUtils.hasText(value)) {
                    continue;
                }
                if (firstNonBlank == null) {
                    firstNonBlank = value;
                }
                if (!isPrivateProxyAddress(value)) {
                    return value;
                }
            }
            if (firstNonBlank != null) {
                return firstNonBlank;
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private static boolean isPrivateProxyAddress(String ip) {
        String v = ip.toLowerCase(java.util.Locale.ROOT);
        if (v.startsWith("::") || v.startsWith("0:0:")) {
            return v.equals("::1") || v.startsWith("fc") || v.startsWith("fd") || v.startsWith("fe80:");
        }
        if (v.startsWith("fe80:") || v.startsWith("fc") || v.startsWith("fd")) {
            return true;
        }
        if (v.startsWith("10.") || v.startsWith("127.") || v.startsWith("192.168.")) {
            return true;
        }
        if (v.startsWith("172.")) {
            try {
                int second = Integer.parseInt(v.split("\\.")[1]);
                return second >= 16 && second <= 31;
            } catch (RuntimeException ex) {
                return false;
            }
        }
        return false;
    }
}
