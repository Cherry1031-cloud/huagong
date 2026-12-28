package com.huagong.erp.platform.performance.attendance;

import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceClock;
import com.huagong.erp.platform.performance.attendance.entity.HrAttendanceGroup;
import com.huagong.erp.platform.performance.attendance.service.AttendanceClockService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Covers the network matching rules used by Wi-Fi / company-network punch:
 * SSID may contain spaces and Chinese separators, BSSID ignores separators and
 * case, and IP/CIDR hits are reported as NETWORK instead of WIFI.
 */
class AttendanceClockServiceNetworkTest {

    private static Object match(HrAttendanceGroup group, String ip, String ssid, String bssid) {
        try {
            Method method = AttendanceClockService.class.getDeclaredMethod(
                    "matchNetwork", HrAttendanceGroup.class, String.class, String.class, String.class);
            method.setAccessible(true);
            return method.invoke(null, group, ip, ssid, bssid);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Object accessor(Object record, String name) {
        try {
            Method method = record.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            return method.invoke(record);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Object matched(Object record) {
        return accessor(record, "matched");
    }

    @Test
    void matchesSsidWithSpacesAndChineseSeparators() {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setWifiSsids("Yu Shuo WiFi，备用 WiFi;Other");

        assertThat(matched(match(group, null, "Yu Shuo WiFi", null))).isEqualTo(true);
        assertThat(matched(match(group, null, "备用 WiFi", null))).isEqualTo(true);
        assertThat(matched(match(group, null, "yu shuo wifi", null))).isEqualTo(true);
        // Must not split SSID on spaces.
        assertThat(matched(match(group, null, "Yu", null))).isEqualTo(false);
        assertThat(accessor(match(group, null, "Yu Shuo WiFi", null), "source"))
                .isEqualTo(HrAttendanceClock.SOURCE_WIFI);
    }

    @Test
    void matchesBssidIgnoringSeparatorsAndCase() {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setWifiBssids("AA:BB:CC:DD:EE:FF, 11-22-33-44-55-66");

        assertThat(matched(match(group, null, null, "aa-bb-cc-dd-ee-ff"))).isEqualTo(true);
        assertThat(matched(match(group, null, null, "AABBCCDDEEFF"))).isEqualTo(true);
        assertThat(matched(match(group, null, null, "11:22:33:44:55:66"))).isEqualTo(true);
        assertThat(matched(match(group, null, null, "AA:BB:CC:DD:EE:00"))).isEqualTo(false);
    }

    @Test
    void matchesIpCidrAndReportsNetworkSource() {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setAllowedIpCidrs("192.168.1.0/24");

        Object hit = match(group, "192.168.1.20", null, null);
        assertThat(matched(hit)).isEqualTo(true);
        assertThat(accessor(hit, "source")).isEqualTo(HrAttendanceClock.SOURCE_NETWORK);

        assertThat(matched(match(group, "10.0.0.5", null, null))).isEqualTo(false);
    }

    @Test
    void ignoresMalformedCidrWithoutThrowing() {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setAllowedIpCidrs("192.168.1.0/99, 192.168.1.0/24");

        Object hit = match(group, "192.168.1.20", null, null);
        assertThat(matched(hit)).isEqualTo(true);
        assertThat(accessor(hit, "source")).isEqualTo(HrAttendanceClock.SOURCE_NETWORK);

        HrAttendanceGroup onlyBad = new HrAttendanceGroup();
        onlyBad.setAllowedIpCidrs("192.168.1.0/99");
        assertThat(matched(match(onlyBad, "192.168.1.20", null, null))).isEqualTo(false);
    }

    @Test
    void returnsNoneWhenNothingMatches() {
        HrAttendanceGroup group = new HrAttendanceGroup();
        group.setWifiSsids("Office");
        group.setWifiBssids("AA:BB:CC:DD:EE:FF");
        group.setAllowedIpCidrs("192.168.1.0/24");

        Object miss = match(group, "10.0.0.8", "Home WiFi", "00:11:22:33:44:55");
        assertThat(matched(miss)).isEqualTo(false);
        assertThat(accessor(miss, "source")).isNull();
    }
}
