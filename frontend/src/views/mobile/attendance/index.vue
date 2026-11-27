<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import dayjs from 'dayjs';
import { getNativeWifiInfo } from '@/utils/native-app';
import { clockAttendance, fetchClockStatus, fetchMyClocks } from '@/service/api';
import type { AttendanceClockView, ClockStatus } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileAttendance'
});

const router = useRouter();
const loading = ref(false);
const clocking = ref(false);
const status = ref<ClockStatus | null>(null);
const wifi = ref<{ ssid?: string; bssid?: string } | null>(null);
const now = ref(dayjs());
const history = ref<AttendanceClockView[]>([]);
const fieldVisible = ref(false);
const fieldReason = ref('');
const pendingType = ref<'IN' | 'OUT'>('IN');
let timer: ReturnType<typeof setInterval> | undefined;

const timeText = computed(() => now.value.format('HH:mm:ss'));
const dateText = computed(() => now.value.format('YYYY 年 MM 月 DD 日 dddd'));

const statusLabels: Record<string, string> = {
  NORMAL: '正常',
  LATE: '迟到',
  EARLY: '早退',
  FIELD: '外勤'
};

const nextType = computed<'IN' | 'OUT' | null>(() => {
  if (!status.value?.workday) return null;
  if (status.value.canClockIn) return 'IN';
  if (status.value.canClockOut) return 'OUT';
  return null;
});

const buttonLabel = computed(() => {
  if (!nextType.value) return '今日已完成打卡';
  const action = nextType.value === 'IN' ? '上班' : '下班';
  return status.value?.onCompanyNetwork ? `${action}打卡` : `外勤${action}打卡`;
});

async function load() {
  loading.value = true;
  wifi.value = await getNativeWifiInfo();
  const { data, error } = await fetchClockStatus({
    wifiSsid: wifi.value?.ssid,
    wifiBssid: wifi.value?.bssid
  });
  const historyRes = await fetchMyClocks(dayjs().format('YYYY-MM'));
  loading.value = false;
  if (!error && data) status.value = data;
  if (!historyRes.error && historyRes.data) history.value = historyRes.data;
}

async function doClock() {
  if (!nextType.value) return;
  if (!status.value?.onCompanyNetwork) {
    pendingType.value = nextType.value;
    fieldReason.value = '';
    fieldVisible.value = true;
    return;
  }
  await submitClock(nextType.value);
}

async function submitFieldClock() {
  if (!fieldReason.value.trim()) {
    window.$message?.warning('请填写外勤理由');
    return;
  }
  await submitClock(pendingType.value, fieldReason.value.trim());
  fieldVisible.value = false;
}

async function submitClock(type: 'IN' | 'OUT', reason?: string) {
  clocking.value = true;
  const res = await clockAttendance({
    clockType: type,
    reason,
    wifiSsid: wifi.value?.ssid,
    wifiBssid: wifi.value?.bssid
  });
  clocking.value = false;
  if (res.error) return;
  window.$message?.success(type === 'IN' ? '上班打卡成功' : '下班打卡成功');
  await load();
}

function clockText(type: string) {
  return type === 'IN' ? '上班' : '下班';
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
      <div class="rounded-12px bg-gradient-to-r from-blue-600 to-blue-500 p-18px text-white">
        <div class="text-12px text-white/80">{{ dateText }}</div>
        <div class="mt-6px text-32px font-600 tracking-wide">{{ timeText }}</div>
        <div class="mt-8px flex items-center gap-6px text-12px text-white/85">
          <span class="h-7px w-7px rounded-full" :class="status?.onCompanyNetwork ? 'bg-green-300' : 'bg-orange-300'" />
          {{ status?.networkLabel || '网络检测中' }}
        </div>
      </div>

      <NAlert
        v-if="status && !status.workday"
        class="mt-12px"
        type="info"
        :bordered="false"
        :title="status.holidayName || '休息日'"
      >
        今天不是法定工作日，无需打卡。
      </NAlert>

      <div v-else-if="status" class="mt-12px rounded-10px bg-white p-14px shadow-sm">
        <div class="flex items-center justify-between text-13px text-gray-500">
          <span>工作时间</span>
          <span>{{ status.workStart }} - {{ status.workEnd }}（弹性 {{ status.flexMinutes }} 分钟）</span>
        </div>
        <div class="mt-10px flex justify-between text-13px">
          <span>上班</span>
          <span>
            {{ status.records.find(item => item.clockType === 'IN')?.clockTime?.slice(11, 16) || '未打卡' }}
          </span>
        </div>
        <div class="mt-8px flex justify-between text-13px">
          <span>下班</span>
          <span>
            {{ status.records.find(item => item.clockType === 'OUT')?.clockTime?.slice(11, 16) || '未打卡' }}
          </span>
        </div>
        <NButton
          class="mt-14px"
          block
          size="large"
          :type="nextType ? (status.onCompanyNetwork ? 'primary' : 'warning') : 'default'"
          :disabled="!nextType"
          :loading="clocking"
          @click="doClock"
        >
          {{ buttonLabel }}
        </NButton>
        <p v-if="nextType && !status.onCompanyNetwork" class="mb-0 mt-8px text-center text-11px text-orange-500">
          当前不在公司 Wi-Fi，打卡将记录为外勤，需要填写理由
        </p>
      </div>

      <div class="mb-8px mt-18px flex items-center justify-between">
        <span class="text-15px font-500">本月记录</span>
        <NButton text type="primary" size="small" @click="router.push('/m/leave')">请假</NButton>
      </div>
      <div v-if="history.length" class="flex flex-col gap-8px">
        <div v-for="item in history" :key="item.id" class="rounded-10px bg-white p-12px shadow-sm">
          <div class="flex items-center justify-between text-13px">
            <span>{{ item.workDate }} · {{ clockText(item.clockType) }}</span>
            <span class="text-gray-500">{{ item.clockTime?.slice(11, 16) }}</span>
          </div>
          <div class="mt-4px flex items-center justify-between text-11px text-gray-400">
            <span>{{ item.method === 'FIELD' ? '外勤' : '公司 Wi-Fi' }}</span>
            <span>{{ statusLabels[item.status] || item.status }}</span>
          </div>
          <div v-if="item.reason" class="mt-4px text-11px text-orange-500">{{ item.reason }}</div>
        </div>
      </div>
      <div v-else class="rounded-10px bg-white p-20px text-center text-13px text-gray-400">本月暂无打卡记录</div>
    </NSpin>

    <NModal v-model:show="fieldVisible" preset="card" title="外勤打卡" class="w-92vw max-w-420px">
      <NAlert type="warning" :bordered="false" class="mb-12px">
        当前未连接公司 Wi-Fi，请填写外勤原因，提交后会记录为外勤。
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
  </MobileShell>
</template>
