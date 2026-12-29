package com.huagong.erp.platform.performance.attendance;

import com.huagong.erp.platform.performance.attendance.dto.NextPunchView;
import com.huagong.erp.platform.performance.attendance.dto.ShiftSegment;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.service.AttendanceClockService;
import com.huagong.erp.platform.performance.attendance.service.ShiftRule;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class AttendanceNextPunchTest {

    @Test
    void lunchBreakPrioritizesMorningOutBeforeAfternoonIn() {
        AttendanceClockService service = mock(AttendanceClockService.class, CALLS_REAL_METHODS);
        ShiftRule rule = new ShiftRule(10L, "FIXED",
                List.of(new ShiftSegment("09:00", "12:00"), new ShiftSegment("13:00", "18:00")),
                0, 0, Set.of(1, 2, 3, 4, 5));
        HrAttendanceClock morningIn = new HrAttendanceClock();
        morningIn.setClockType(HrAttendanceClock.IN);
        morningIn.setSlotNo(1);
        morningIn.setClockTime(LocalDateTime.of(2026, 12, 21, 9, 0));

        NextPunchView next = service.nextPunch(rule, List.of(morningIn), LocalTime.of(12, 30));
        assertThat(next).isNotNull();
        assertThat(next.slotNo()).isEqualTo(1);
        assertThat(next.clockType()).isEqualTo(HrAttendanceClock.OUT);

        HrAttendanceClock morningOut = new HrAttendanceClock();
        morningOut.setClockType(HrAttendanceClock.OUT);
        morningOut.setSlotNo(1);
        morningOut.setClockTime(LocalDateTime.of(2026, 12, 21, 12, 30));

        NextPunchView afterOut = service.nextPunch(rule, List.of(morningIn, morningOut), LocalTime.of(12, 31));
        assertThat(afterOut).isNotNull();
        assertThat(afterOut.slotNo()).isEqualTo(2);
        assertThat(afterOut.clockType()).isEqualTo(HrAttendanceClock.IN);
    }
}
