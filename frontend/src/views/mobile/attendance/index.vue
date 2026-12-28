<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import dayjs from 'dayjs';
import { getNativeWifiInfo } from '@/utils/native-app';
import {
  cancelAttendanceApply,
  clockAttendance,
  fetchClockStatus,
  fetchMyAttendanceApplies,
  fetchMyAttendanceCalendar,
  fetchMyAttendanceSummary,
  submitAttendanceApply
} from '@/service/api';
import type { AttendanceApplyView, AttendanceDayView, AttendanceSummary } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileAttendance'
});

const router = useRouter();
const loading = ref(false);
const clocking = ref(false);
const status = ref<ClockStatusLike | null>(null);
const wifi = ref<{ ssid?: string; bssid?: string } | null>(null);
const geo = ref<{ latitude?: number; longitude?: number; address?: string }>({});
const now = ref(dayjs());
const summary = ref<AttendanceSummary | null>(null);
const calendar = ref<AttendanceDayView[]>([]);
const applies = ref<AttendanceApplyView[]>([]);
const fieldVisible = ref(false);
const fieldReason = ref('');
const pendingType = ref<'IN' | 'OUT'>('IN');
const pendingSlot = ref<number | null>(null);
const message = ref<string | null>(null);
const applyVisible = ref(false);
const applyType = ref<'MAKEUP' | 'OVERTIME' | 'OUTING' | 'TRIP'>('MAKEUP');
const applyDate = ref(dayjs().format('YYYY-MM-DD'));
const applyStart = ref('09:00');
const applyEnd = ref('18:00');
const applyClockType = ref<'IN' | 'OUT'>('IN');
const applySlotNo = ref(1);
const applyReason = ref('');
const applying = ref(false);
let timer: ReturnType<typeof setInterval> | undefined;

interface ClockStatusLike {
  date: string;
  workday: boolean;
  holidayName: string | null;
  onCompanyNetwork: boolean;
  networkLabel: string;
  workStart: string;
  workEnd: string;
  flexMinutes: number;
  canClockIn: boolean;
  canClockOut: boolean;
  records: Array<Record<string, any>>;
  groupName?: string | null;
  shiftName?: string | null;
  nextPunch?: { slotNo: number; clockType: 'IN' | 'OUT'; label: string | null; start?: string | null; end?: string | null } | null;
  canPunch?: boolean;
  punchHint?: string | null;
  locationMatched?: boolean;
  locationLabel?: string | null;
  fieldEnabled?: boolean;
  fieldNeedReason?: boolean;
  todayStatus?: string | null;
  segments?: Array<{
    slotNo: number;
    label: string | null;
    start: string | null;
    end: string | null;
    inTime: string | null;
    outTime: string | null;
    inStatus: string | null;
    outStatus: string | null;
    complete: boolean;
    missing: boolean;
  }>;
}

const timeText = computed(() => now.value.format('HH:mm:ss'));
const dateText = computed(() => now.value.format('YYYY 年 MM 月 DD 日 dddd'));

const statusLabels: Record<string, string> = {
  NORMAL: '正常',
  LATE: '迟到',
  EARLY: '早退',
  FIELD: '外勤',
  LATE_EARLY: '迟到/早退',
  MISSING: '缺卡',
  ABSENT: '旷工',
  LEAVE: '请假',
  REST: '休息',
  HOLIDAY: '节假日'
};

const applyTypeLabels: Record<string, string> = {
  MAKEUP: '补卡',
  OVERTIME: '加班',
  OUTING: '外出',
  TRIP: '出差'
};

const nextPunch = computed(() => status.value?.nextPunch ?? null);

const buttonLabel = computed(() => {
  if (!status.value) return '加载中';
  if (!status.value.workday) return '今日休息';
  if (!nextPunch.value) return '今日已完成打卡';
  return nextPunch.value.label || (nextPunch.value.clockType === 'IN' ? '上班打卡' : '下班打卡');
});

const networkText = computed(() => {
  const current = status.value;
  if (!current) return '网络检测中';
  if (current.onCompanyNetwork && current.locationMatched) return `已定位：${current.locationLabel || '打卡地点'}`;
  if (current.onCompanyNetwork) return current.networkLabel || '公司网络';
  return current.networkLabel || '未在打卡范围';
});

function locate(): Promise<{ latitude?: number; longitude?: number }> {
  return new Promise(resolve => {
    if (!navigator.geolocation) {
      resolve({});
      return;
    }
    navigator.geolocation.getCurrentPosition(
      position => resolve({ latitude: position.coords.latitude, longitude: position.coords.longitude }),
      () => resolve({}),
      { enableHighAccuracy: true, timeout: 5000, maximumAge: 60000 }
    );
  });
}

async function load() {
  loading.value = true;
  wifi.value = await getNativeWifiInfo();
  geo.value = await locate();
  const month = dayjs().format('YYYY-MM');
  const { data, error } = await fetchClockStatus({
    wifiSsid: wifi.value?.ssid,
    wifiBssid: wifi.value?.bssid,
    latitude: geo.value.latitude,
    longitude: geo.value.longitude
  });
  loading.value = false;
  if (!error && data) status.value = data as unknown as ClockStatusLike;
  const [summaryRes, calendarRes, applyRes] = await Promise.all([
    fetchMyAttendanceSummary(month),
    fetchMyAttendanceCalendar(month),
    fetchMyAttendanceApplies({ current: 1, size: 10 })
  ]);
  if (!summaryRes.error && summaryRes.data) summary.value = summaryRes.data;
  if (!calendarRes.error && calendarRes.data) calendar.value = calendarRes.data;
  if (!applyRes.error && applyRes.data) applies.value = applyRes.data.records;
}

async function doClock() {
  const current = status.value;
  const next = nextPunch.value;
  if (!current || !next || !current.canPunch) return;
  if (current.onCompanyNetwork) {
    await submitClock(next.clockType, next.slotNo, undefined);
    return;
  }
  pendingType.value = next.clockType;
  pendingSlot.value = next.slotNo;
  fieldReason.value = '';
  fieldVisible.value = true;
}

async function submitFieldClock() {
  if (status.value?.fieldNeedReason !== false && !fieldReason.value.trim()) {
    window.$message?.warning('请填写外勤理由');
    return;
  }
  await submitClock(pendingType.value, pendingSlot.value, fieldReason.value.trim() || undefined);
  fieldVisible.value = false;
}

async function submitClock(type: 'IN' | 'OUT', slotNo: number | null, reason?: string) {
  clocking.value = true;
  message.value = null;
  const res = await clockAttendance({
    clockType: type,
    slotNo,
    reason,
    wifiSsid: wifi.value?.ssid,
    wifiBssid: wifi.value?.bssid,
    latitude: geo.value.latitude,
    longitude: geo.value.longitude,
    device: 'H5'
  });
  clocking.value = false;
  if (res.error) {
    message.value = res.error.message || '打卡失败';
    return;
  }
  message.value = type === 'IN' ? '上班打卡成功' : '下班打卡成功';
  window.$message?.success(message.value);
  await load();
}

function openApply(type: 'MAKEUP' | 'OVERTIME' | 'OUTING' | 'TRIP') {
  applyType.value = type;
  applyDate.value = dayjs().format('YYYY-MM-DD');
  applyStart.value = type === 'OVERTIME' ? '18:30' : '09:00';
  applyEnd.value = type === 'OVERTIME' ? '20:30' : '18:00';
  applyClockType.value = 'IN';
  applySlotNo.value = 1;
  applyReason.value = '';
  applyVisible.value = true;
}

async function submitApply() {
  if (!applyReason.value.trim()) {
    window.$message?.warning('请填写申请理由');
    return;
  }
  applying.value = true;
  const payload: {
    applyType: string;
    applyDate: string;
    startTime?: string | null;
    endTime?: string | null;
    slotNo?: number | null;
    clockType?: string | null;
    reason: string;
  } = {
    applyType: applyType.value,
    applyDate: applyDate.value,
    reason: applyReason.value.trim()
  };
  if (applyType.value === 'MAKEUP') {
    payload.clockType = applyClockType.value;
    payload.slotNo = applySlotNo.value;
    payload.startTime = `${applyDate.value}T${applyStart.value}:00`;
  } else if (applyType.value === 'OVERTIME') {
    payload.startTime = `${applyDate.value}T${applyStart.value}:00`;
    payload.endTime = `${applyDate.value}T${applyEnd.value}:00`;
  }
  const res = await submitAttendanceApply(payload);
  applying.value = false;
  if (res.error) return;
  applyVisible.value = false;
  window.$message?.success('申请已提交，等待审批');
  await load();
}

async function revokeApply(item: AttendanceApplyView) {
  const res = await cancelAttendanceApply(item.id);
  if (res.error) return;
  window.$message?.success('已撤销');
  await load();
}

function clockText(type: string | null | undefined) {
  return type === 'IN' ? '上班' : '下班';
}

function sourceText(source: string | null | undefined) {
  return ({ WIFI: '公司 Wi-Fi', LOCATION: '定位打卡', FIELD: '外勤', MAKEUP: '补卡', COMPANY: '公司打卡' })[
    source || ''
  ] || source || '-';
}

onMounted(() => {
  load();
  timer = setInterval(() => {
    now.value = dayjs();
  }, 1000);
});

onBeforeUnmount(() => {
  if (timer) clearInterval(timer);
});
</script>

<template>
  <MobileShell title="考勤打卡">
    <NSpin :show="loading">
      <div class="rounded-16px bg-gradient-to-br from-blue-600 to-blue-400 p-18px text-white shadow">
        <div class="flex items-center justify-between text-12px text-white/85">
          <span>{{ dateText }}</span>
          <span>{{ status?.groupName || '考勤打卡' }}</span>
        </div>
        <div class="mt-8px text-40px font-700 tracking-wide">{{ timeText }}</div>
        <div class="mt-4px text-12px text-white/90">
          {{ status?.shiftName || '默认班次' }}
          <template v-if="status?.workStart"> · {{ status.workStart }}-{{ status.workEnd }}</template>
          <template v-if="(status?.flexMinutes || 0) > 0"> · 弹性 {{ status?.flexMinutes }} 分钟</template>
        </div>
        <div class="mt-10px flex items-center gap-6px text-12px text-white/90">
          <span
            class="h-7px w-7px rounded-full"
            :class="status?.onCompanyNetwork ? 'bg-green-300' : 'bg-orange-300'"
          />
          <span class="flex-1">{{ networkText }}</span>
          <NButton text size="tiny" class="!text-white" @click="load">刷新</NButton>
        </div>
      </div>

      <div class="mt-14px flex flex-col items-center">
        <div
          class="flex h-40 w-40 flex-col items-center justify-center rounded-full text-white shadow-lg transition"
          :class="
            status?.workday && status?.canPunch
              ? status?.onCompanyNetwork
                ? 'bg-blue-500 active:scale-95'
                : 'bg-orange-500 active:scale-95'
              : 'bg-gray-300'
          "
          @click="doClock"
        >
          <span class="text-17px font-700">{{ clocking ? '打卡中…' : buttonLabel }}</span>
          <span v-if="nextPunch?.start" class="mt-2px text-11px text-white/85">
            {{ nextPunch.start }}-{{ nextPunch.end }}
          </span>
        </div>
        <p class="mb-0 mt-10px text-center text-12px text-gray-500">{{ status?.punchHint || '' }}</p>
        <p v-if="message" class="mb-0 mt-4px text-center text-12px text-blue-500">{{ message }}</p>
      </div>

      <div class="mt-16px grid grid-cols-5 gap-8px rounded-12px bg-white p-12px shadow-sm">
        <div class="flex flex-col items-center gap-4px" @click="openApply('MAKEUP')">
          <div class="flex h-38px w-38px items-center justify-center rounded-full bg-blue-50 text-16px">补</div>
          <span class="text-11px text-gray-600">补卡</span>
        </div>
        <div class="flex flex-col items-center gap-4px" @click="openApply('OVERTIME')">
          <div class="flex h-38px w-38px items-center justify-center rounded-full bg-blue-50 text-16px">加</div>
          <span class="text-11px text-gray-600">加班</span>
        </div>
        <div class="flex flex-col items-center gap-4px" @click="openApply('OUTING')">
          <div class="flex h-38px w-38px items-center justify-center rounded-full bg-blue-50 text-16px">外</div>
          <span class="text-11px text-gray-600">外出</span>
        </div>
        <div class="flex flex-col items-center gap-4px" @click="openApply('TRIP')">
          <div class="flex h-38px w-38px items-center justify-center rounded-full bg-blue-50 text-16px">差</div>
          <span class="text-11px text-gray-600">出差</span>
        </div>
        <div class="flex flex-col items-center gap-4px" @click="router.push('/m/leave')">
          <div class="flex h-38px w-38px items-center justify-center rounded-full bg-blue-50 text-16px">假</div>
          <span class="text-11px text-gray-600">请假</span>
        </div>
      </div>

      <div v-if="status && !status.workday" class="mt-12px">
        <NAlert type="info" :bordered="false" :title="status.holidayName || '休息日'">
          今天不是工作日，无需打卡。
        </NAlert>
      </div>

      <div v-else-if="status?.segments?.length" class="mt-12px rounded-12px bg-white p-14px shadow-sm">
        <div class="mb-8px flex items-center justify-between">
          <span class="text-14px font-600">今日打卡</span>
          <span class="text-12px text-gray-400">{{ statusLabels[status.todayStatus || ''] || '未打卡' }}</span>
        </div>
        <div v-for="seg in status.segments" :key="seg.slotNo" class="mt-8px flex items-center justify-between text-13px">
          <div class="w-64px text-gray-600">{{ seg.label || `第${seg.slotNo}段` }}</div>
          <div class="flex-1 text-12px text-gray-500">
            上班 {{ seg.inTime?.slice(11, 16) || '--:--' }} · 下班 {{ seg.outTime?.slice(11, 16) || '--:--' }}
          </div>
          <span
            class="text-11px"
            :class="seg.complete ? 'text-green-600' : seg.missing ? 'text-red-500' : 'text-gray-400'"
          >
            {{ seg.complete ? '已完成' : seg.missing ? '缺卡' : '未开始' }}
          </span>
        </div>
      </div>

      <div v-if="summary" class="mt-12px rounded-12px bg-white p-14px shadow-sm">
        <div class="mb-10px flex items-center justify-between">
          <span class="text-14px font-600">本月统计</span>
          <span class="text-11px text-gray-400">{{ summary.month }}</span>
        </div>
        <div class="grid grid-cols-5 gap-4px text-center">
          <div>
            <div class="text-16px font-700">{{ summary.actualDays }}/{{ summary.shouldDays }}</div>
            <div class="text-11px text-gray-400">出勤</div>
          </div>
          <div>
            <div class="text-16px font-700">{{ summary.lateCount }}</div>
            <div class="text-11px text-gray-400">迟到</div>
          </div>
          <div>
            <div class="text-16px font-700">{{ summary.earlyCount }}</div>
            <div class="text-11px text-gray-400">早退</div>
          </div>
          <div>
            <div class="text-16px font-700">{{ summary.missingCount }}</div>
            <div class="text-11px text-gray-400">缺卡</div>
          </div>
          <div>
            <div class="text-16px font-700">{{ summary.overtimeHours }}h</div>
            <div class="text-11px text-gray-400">加班</div>
          </div>
        </div>
      </div>

      <div v-if="applies.length" class="mt-12px rounded-12px bg-white p-14px shadow-sm">
        <div class="mb-8px text-14px font-600">我的申请</div>
        <div v-for="item in applies.slice(0, 5)" :key="item.id" class="mt-8px flex items-center justify-between text-12px">
          <div class="min-w-0 flex-1">
            <div class="text-gray-700">{{ applyTypeLabels[item.applyType] || item.applyType }} · {{ item.applyDate }}</div>
            <div class="truncate text-11px text-gray-400">{{ item.reason }}</div>
          </div>
          <NButton v-if="item.status === 'PENDING'" text size="tiny" type="primary" @click="revokeApply(item)">
            撤销
          </NButton>
          <span v-else class="text-11px text-gray-400">
            {{ ({ PENDING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', CANCELLED: '已撤销' })[item.status] || item.status }}
          </span>
        </div>
      </div>

      <div class="mb-8px mt-16px flex items-center justify-between">
        <span class="text-15px font-500">本月记录</span>
        <span class="text-12px text-gray-400">{{ calendar.length }} 天</span>
      </div>
      <div v-if="calendar.length" class="flex flex-col gap-8px">
        <div v-for="item in [...calendar].reverse()" :key="item.workDate" class="rounded-10px bg-white p-12px shadow-sm">
          <div class="flex items-center justify-between text-13px">
            <span>{{ item.workDate }}</span>
            <span class="text-12px text-gray-500">{{ statusLabels[item.status] || item.status }}</span>
          </div>
          <div class="mt-4px text-11px text-gray-400">
            上班 {{ item.inTime?.slice(11, 16) || '--:--' }} · 下班 {{ item.outTime?.slice(11, 16) || '--:--' }}
            <template v-if="item.lateMinutes"> · 迟到 {{ item.lateMinutes }} 分</template>
            <template v-if="item.earlyMinutes"> · 早退 {{ item.earlyMinutes }} 分</template>
            <template v-if="item.missingCount"> · 缺卡 {{ item.missingCount }} 次</template>
            <template v-if="item.overtimeMinutes"> · 加班 {{ item.overtimeMinutes }} 分</template>
            <template v-if="item.remark"> · {{ item.remark }}</template>
          </div>
        </div>
      </div>
      <div v-else class="rounded-10px bg-white p-20px text-center text-13px text-gray-400">本月暂无考勤数据</div>

      <div v-if="status?.records?.length" class="mb-8px mt-16px text-15px font-500">今日打卡流水</div>
      <div v-if="status?.records?.length" class="flex flex-col gap-8px">
        <div v-for="item in status.records" :key="String(item.id)" class="rounded-10px bg-white p-12px shadow-sm">
          <div class="flex items-center justify-between text-13px">
            <span>{{ item.slotLabel || clockText(item.clockType) }} · {{ item.clockType === 'IN' ? '上班' : '下班' }}</span>
            <span class="text-gray-500">{{ String(item.clockTime || '').slice(11, 16) }}</span>
          </div>
          <div class="mt-4px flex items-center justify-between text-11px text-gray-400">
            <span>{{ sourceText(item.source || item.method) }}</span>
            <span>{{ statusLabels[item.status || ''] || item.status }}</span>
          </div>
          <div v-if="item.reason" class="mt-4px text-11px text-orange-500">{{ item.reason }}</div>
        </div>
      </div>
    </NSpin>

    <NModal v-model:show="fieldVisible" preset="card" title="外勤打卡" class="w-92vw max-w-420px">
      <NAlert type="warning" :bordered="false" class="mb-12px">
        当前未在打卡范围内（{{ status?.networkLabel || '外勤网络' }}），打卡将记录为外勤。
      </NAlert>
      <NInput
        v-model:value="fieldReason"
        type="textarea"
        :rows="3"
        maxlength="500"
        show-count
        placeholder="例如：客户现场拜访 / 仓库盘点 / 手机热点"
      />
      <template #footer>
        <div class="flex justify-end gap-8px">
          <NButton @click="fieldVisible = false">取消</NButton>
          <NButton type="warning" :loading="clocking" @click="submitFieldClock">确认外勤打卡</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="applyVisible" preset="card" :title="`${applyTypeLabels[applyType]}申请`" class="w-92vw max-w-420px">
      <div class="flex flex-col gap-10px">
        <NInput v-model:value="applyDate" placeholder="日期 YYYY-MM-DD" />
        <template v-if="applyType === 'MAKEUP'">
          <div class="flex gap-8px">
            <NButton
              size="small"
              :type="applyClockType === 'IN' ? 'primary' : 'default'"
              @click="applyClockType = 'IN'; applyStart = '09:00'"
            >
              上班卡
            </NButton>
            <NButton
              size="small"
              :type="applyClockType === 'OUT' ? 'primary' : 'default'"
              @click="applyClockType = 'OUT'; applyStart = '18:00'"
            >
              下班卡
            </NButton>
          </div>
          <div v-if="(status?.segments?.length || 0) > 1" class="flex flex-wrap gap-8px">
            <NButton
              v-for="seg in status?.segments"
              :key="seg.slotNo"
              size="small"
              :type="applySlotNo === seg.slotNo ? 'primary' : 'default'"
              @click="applySlotNo = seg.slotNo"
            >
              {{ seg.label || `第${seg.slotNo}段` }}
            </NButton>
          </div>
          <NInput v-model:value="applyStart" placeholder="补卡时间 HH:mm" />
        </template>
        <template v-if="applyType === 'OVERTIME'">
          <div class="flex gap-8px">
            <NInput v-model:value="applyStart" placeholder="开始 HH:mm" />
            <NInput v-model:value="applyEnd" placeholder="结束 HH:mm" />
          </div>
        </template>
        <NInput
          v-model:value="applyReason"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-count
          placeholder="申请理由（必填）"
        />
      </div>
      <template #footer>
        <div class="flex justify-end gap-8px">
          <NButton @click="applyVisible = false">取消</NButton>
          <NButton type="primary" :loading="applying" @click="submitApply">提交</NButton>
        </div>
      </template>
    </NModal>
  </MobileShell>
</template>
