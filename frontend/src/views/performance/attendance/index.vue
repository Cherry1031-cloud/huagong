<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  aggregateAttendance,
  createAttendance,
  createHoliday,
  deleteAttendance,
  deleteHoliday,
  fetchAttendancePage,
  fetchAttendanceSetting,
  fetchHolidays,
  fetchUserPage,
  updateAttendance,
  updateAttendanceSetting
} from '@/service/api';
import type { AttendancePayload, AttendanceSetting, AttendanceView, HolidayView, UserView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'PerformanceAttendance'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<AttendanceView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  period: dayjs().format('YYYY-MM') as string | null
});

const users = ref<UserView[]>([]);
const userOptions = computed<SelectOption[]>(() =>
  users.value.map(user => ({ label: `${user.realName || user.username}（${user.username}）`, value: user.id }))
);

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(2)
    .replace(/\.?0+$/, '');
}

const columns: DataTableColumns<AttendanceView> = [
  {
    title: '员工',
    key: 'employee',
    minWidth: 180,
    render: row => `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  { title: '月份', key: 'period', width: 100 },
  { title: '应出勤', key: 'standardDays', width: 100, render: row => quantity(row.standardDays) },
  { title: '实际出勤', key: 'attendanceDays', width: 100, render: row => quantity(row.attendanceDays) },
  { title: '请假', key: 'leaveDays', width: 90, render: row => quantity(row.leaveDays) },
  { title: '缺勤', key: 'absentDays', width: 90, render: row => quantity(row.absentDays) },
  { title: '加班小时', key: 'overtimeHours', width: 100, render: row => quantity(row.overtimeHours) },
  { title: '迟到次数', key: 'lateCount', width: 100, render: row => row.lateCount ?? 0 },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('hr:attendance:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('hr:attendance:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该考勤记录？'
              }
            )
          ]
        }
      )
  }
];

interface AttendanceForm {
  id: string;
  userId: string | null;
  period: number | null;
  standardDays: number;
  attendanceDays: number;
  leaveDays: number;
  absentDays: number;
  overtimeHours: number;
  lateCount: number;
  remark: string;
}

function emptyForm(): AttendanceForm {
  return {
    id: '',
    userId: null,
    period: Date.now(),
    standardDays: 21.75,
    attendanceDays: 21.75,
    leaveDays: 0,
    absentDays: 0,
    overtimeHours: 0,
    lateCount: 0,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<AttendanceForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; period?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.period) params.period = query.period;
  const { data, error } = await fetchAttendancePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadUsers() {
  const { data, error } = await fetchUserPage({ current: 1, size: 200 });
  if (!error && data) users.value = data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.period = dayjs().format('YYYY-MM');
  query.current = 1;
  load();
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

function onPageSizeChange(size: number) {
  query.size = size;
  query.current = 1;
  load();
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: AttendanceView) {
  Object.assign(form, {
    id: row.id,
    userId: row.userId,
    period: dayjs(`${row.period}-01`).valueOf(),
    standardDays: Number(row.standardDays || 0),
    attendanceDays: Number(row.attendanceDays || 0),
    leaveDays: Number(row.leaveDays || 0),
    absentDays: Number(row.absentDays || 0),
    overtimeHours: Number(row.overtimeHours || 0),
    lateCount: row.lateCount || 0,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.userId || !form.period) {
    message.error('请选择员工与考勤月份');
    return;
  }
  const payload: AttendancePayload = {
    userId: form.userId,
    period: dayjs(form.period).format('YYYY-MM'),
    standardDays: Number(form.standardDays || 0),
    attendanceDays: Number(form.attendanceDays || 0),
    leaveDays: Number(form.leaveDays || 0),
    absentDays: Number(form.absentDays || 0),
    overtimeHours: Number(form.overtimeHours || 0),
    lateCount: Number(form.lateCount || 0),
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateAttendance(form.id, payload) : await createAttendance(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: AttendanceView) {
  const res = await deleteAttendance(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

const settingForm = reactive<AttendanceSetting>({
  workStart: '09:00',
  workEnd: '18:00',
  flexMinutes: 30,
  companyNetworkName: '公司 Wi-Fi',
  allowedIpCidrs: '',
  allowedSsids: '',
  allowedBssids: ''
});
const settingSaving = ref(false);
const holidayYear = ref(dayjs().year());
const holidays = ref<HolidayView[]>([]);
const holidaySaving = ref(false);
const holidayForm = reactive({
  date: null as number | null,
  name: '',
  type: 'HOLIDAY'
});

async function loadSetting() {
  const { data, error } = await fetchAttendanceSetting();
  if (!error && data) Object.assign(settingForm, data);
}

async function saveSetting() {
  if (!/^\d{2}:\d{2}$/.test(settingForm.workStart) || !/^\d{2}:\d{2}$/.test(settingForm.workEnd)) {
    message.warning('时间格式应为 HH:mm');
    return;
  }
  settingSaving.value = true;
  const res = await updateAttendanceSetting(settingForm);
  settingSaving.value = false;
  if (!res.error) message.success('考勤设置已保存');
}

async function loadHolidays() {
  const { data, error } = await fetchHolidays(holidayYear.value);
  if (!error && data) holidays.value = data;
}

async function addHoliday() {
  if (!holidayForm.date || !holidayForm.name.trim()) {
    message.warning('请选择日期并填写名称');
    return;
  }
  holidaySaving.value = true;
  const res = await createHoliday({
    holidayDate: dayjs(holidayForm.date).format('YYYY-MM-DD'),
    name: holidayForm.name.trim(),
    type: holidayForm.type
  });
  holidaySaving.value = false;
  if (res.error) return;
  holidayForm.name = '';
  await loadHolidays();
}

async function removeHoliday(id: string) {
  const res = await deleteHoliday(id);
  if (!res.error) await loadHolidays();
}

async function aggregate() {
  const period = query.period || dayjs().format('YYYY-MM');
  const res = await aggregateAttendance(period);
  if (res.error) return;
  message.success(`已汇总 ${res.data || 0} 人的 ${period} 考勤`);
  await load();
}

onMounted(async () => {
  await Promise.all([load(), loadUsers(), loadSetting(), loadHolidays()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper mb-16px" title="Wi-Fi 考勤设置">
      <NAlert type="info" :bordered="false" class="mb-12px">
        员工连接公司 Wi-Fi 后访问系统，后端按出口 IP 判断；App 端还可上报
        SSID/BSSID。未匹配时打卡记为外勤并要求填写理由。
      </NAlert>
      <NGrid :cols="3" :x-gap="12">
        <NGi>
          <NFormItem label="上班时间">
            <NInput v-model:value="settingForm.workStart" placeholder="09:00" />
          </NFormItem>
        </NGi>
        <NGi>
          <NFormItem label="下班时间">
            <NInput v-model:value="settingForm.workEnd" placeholder="18:00" />
          </NFormItem>
        </NGi>
        <NGi>
          <NFormItem label="弹性分钟">
            <NInputNumber v-model:value="settingForm.flexMinutes" class="w-full" :min="0" :max="240" />
          </NFormItem>
        </NGi>
      </NGrid>
      <NFormItem label="公司网络名称">
        <NInput v-model:value="settingForm.companyNetworkName" placeholder="公司 Wi-Fi" />
      </NFormItem>
      <NFormItem label="公司出口 IP/CIDR">
        <NInput
          v-model:value="settingForm.allowedIpCidrs"
          type="textarea"
          :rows="2"
          placeholder="多个用逗号分隔，例如 1.2.3.0/24,5.6.7.8/32"
        />
      </NFormItem>
      <NGrid :cols="2" :x-gap="12">
        <NGi>
          <NFormItem label="允许的 SSID">
            <NInput
              v-model:value="settingForm.allowedSsids"
              type="textarea"
              :rows="2"
              placeholder="App 端读取，多个用逗号分隔"
            />
          </NFormItem>
        </NGi>
        <NGi>
          <NFormItem label="允许的 BSSID">
            <NInput
              v-model:value="settingForm.allowedBssids"
              type="textarea"
              :rows="2"
              placeholder="App 端读取，多个用逗号分隔"
            />
          </NFormItem>
        </NGi>
      </NGrid>
      <div class="flex justify-end">
        <NButton type="primary" :loading="settingSaving" @click="saveSetting">保存设置</NButton>
      </div>
    </NCard>

    <NCard :bordered="false" class="card-wrapper mb-16px" title="节假日 / 调休">
      <div class="mb-12px flex flex-wrap items-end gap-12px">
        <NSelect
          v-model:value="holidayYear"
          class="w-120px"
          :options="[2025, 2026, 2027, 2028].map(year => ({ label: `${year} 年`, value: year }))"
          @update:value="loadHolidays"
        />
        <NDatePicker v-model:value="holidayForm.date" type="date" class="w-160px" />
        <NInput v-model:value="holidayForm.name" class="w-200px" placeholder="节假日名称" />
        <NSelect
          v-model:value="holidayForm.type"
          class="w-140px"
          :options="[
            { label: '法定节假日', value: 'HOLIDAY' },
            { label: '调休工作日', value: 'WORKDAY' }
          ]"
        />
        <NButton type="primary" :loading="holidaySaving" @click="addHoliday">添加</NButton>
      </div>
      <NDataTable
        :columns="[
          { title: '日期', key: 'holidayDate', width: 140 },
          { title: '名称', key: 'name', minWidth: 160 },
          {
            title: '类型',
            key: 'type',
            width: 120,
            render: row => (row.type === 'WORKDAY' ? '调休工作日' : '法定节假日')
          },
          {
            title: '操作',
            key: 'actions',
            width: 80,
            render: row =>
              h(
                NPopconfirm,
                { onPositiveClick: () => removeHoliday(row.id) },
                {
                  trigger: () =>
                    h(
                      NButton,
                      { size: 'small', type: 'error', ghost: true, disabled: !has('hr:attendance:delete') },
                      { default: () => '删除' }
                    ),
                  default: () => '删除该日期配置？'
                }
              )
          }
        ]"
        :data="holidays"
        :row-key="row => row.id"
        :pagination="false"
        size="small"
      />
    </NCard>

    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="员工姓名 / 用户名"
          clearable
          @keyup.enter="search"
        />
        <NInput v-model:value="query.period" class="w-140px" placeholder="YYYY-MM" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton secondary type="primary" @click="aggregate">按打卡汇总</NButton>
        <NButton type="primary" @click="openCreate">新增考勤</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1300"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑考勤' : '新增考勤'" style="width: 720px">
      <NForm label-placement="left" label-width="100">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="员工" required>
              <NSelect v-model:value="form.userId" :options="userOptions" filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="考勤月份" required>
              <NDatePicker v-model:value="form.period" type="month" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="应出勤天数">
              <NInputNumber v-model:value="form.standardDays" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="实际出勤">
              <NInputNumber v-model:value="form.attendanceDays" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="请假天数">
              <NInputNumber v-model:value="form.leaveDays" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="缺勤天数">
              <NInputNumber v-model:value="form.absentDays" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="加班小时">
              <NInputNumber v-model:value="form.overtimeHours" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="迟到次数">
              <NInputNumber v-model:value="form.lateCount" class="w-full" :min="0" :precision="0" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
        <div class="text-12px text-gray-500">缺勤天数将按“基本工资 ÷ 应出勤天数 × 缺勤天数”计入工资单考勤扣款。</div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
