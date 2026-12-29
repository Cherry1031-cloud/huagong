<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  adjustAttendanceDay,
  aggregateAttendance,
  approveAttendanceApply,
  cancelAttendanceApply,
  createAttendance,
  createAttendanceGroup,
  createHoliday,
  createShift,
  deleteAttendance,
  deleteAttendanceGroup,
  deleteHoliday,
  deleteShift,
  fetchAttendanceApplies,
  fetchAttendanceGroups,
  fetchAttendancePage,
  fetchAttendanceReport,
  fetchAttendanceReportDetail,
  fetchHolidays,
  fetchShifts,
  fetchUserPage,
  recalculateAttendance,
  rejectAttendanceApply,
  updateAttendance,
  updateAttendanceGroup,
  updateShift
} from '@/service/api';
import type {
  AttendanceApplyView,
  AttendanceDayAdjustPayload,
  AttendanceDayView,
  AttendanceGroupPayload,
  AttendanceGroupView,
  AttendancePayload,
  AttendanceReportRow,
  AttendanceView,
  ClockLocation,
  HolidayView,
  ShiftPayload,
  ShiftSegment,
  ShiftView,
  UserView
} from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'PerformanceAttendance'
});

const message = useMessage();
const { has } = usePermission();
const activeTab = ref('report');

const users = ref<UserView[]>([]);
const userOptions = computed<SelectOption[]>(() =>
  users.value.map(user => ({
    label: `${user.realName || user.username}（${user.username}）`,
    value: user.id
  }))
);

// ---------------- Report ----------------
const reportLoading = ref(false);
const reportRows = ref<AttendanceReportRow[]>([]);
const reportTotal = ref(0);
const reportQuery = reactive({
  current: 1,
  size: 10,
  keyword: '',
  period: dayjs().format('YYYY-MM') as string | null
});
const recalculating = ref(false);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detailRows = ref<AttendanceDayView[]>([]);
const detailTitle = ref('');

const statusLabels: Record<string, string> = {
  NORMAL: '正常',
  LATE: '迟到',
  EARLY: '早退',
  LATE_EARLY: '迟到/早退',
  MISSING: '缺卡',
  ABSENT: '旷工',
  LEAVE: '请假',
  REST: '休息',
  HOLIDAY: '节假日'
};
const statusTypes: Record<string, 'success' | 'warning' | 'error' | 'info' | 'default'> = {
  NORMAL: 'success',
  LATE: 'warning',
  EARLY: 'warning',
  LATE_EARLY: 'warning',
  MISSING: 'warning',
  ABSENT: 'error',
  LEAVE: 'info',
  REST: 'default',
  HOLIDAY: 'default'
};
const applyTypeLabels: Record<string, string> = {
  MAKEUP: '补卡',
  OVERTIME: '加班',
  OUTING: '外出',
  TRIP: '出差'
};
const applyStatusLabels: Record<string, string> = {
  PENDING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  CANCELLED: '已撤销'
};
const applyStatusTypes: Record<string, 'warning' | 'success' | 'error' | 'default'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELLED: 'default'
};

function minutesText(value: number) {
  return value > 0 ? `${value} 分钟` : '-';
}

const reportColumns: DataTableColumns<AttendanceReportRow> = [
  {
    title: '员工',
    key: 'employee',
    minWidth: 160,
    render: row => `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  { title: '考勤组', key: 'groupName', minWidth: 120, render: row => row.groupName || '-' },
  { title: '班次', key: 'shiftName', minWidth: 140, ellipsis: { tooltip: true }, render: row => row.shiftName || '-' },
  { title: '应出勤', key: 'shouldDays', width: 80, align: 'right' },
  { title: '实际出勤', key: 'actualDays', width: 90, align: 'right' },
  {
    title: '迟到',
    key: 'late',
    width: 110,
    render: row => (row.lateCount > 0 ? `${row.lateCount} 次 / ${minutesText(row.lateMinutes)}` : '-')
  },
  {
    title: '早退',
    key: 'early',
    width: 110,
    render: row => (row.earlyCount > 0 ? `${row.earlyCount} 次 / ${minutesText(row.earlyMinutes)}` : '-')
  },
  { title: '缺卡', key: 'missingCount', width: 80, align: 'right', render: row => row.missingCount || '-' },
  { title: '旷工', key: 'absentDays', width: 80, align: 'right', render: row => row.absentDays || '-' },
  { title: '请假天数', key: 'leaveDays', width: 90, align: 'right', render: row => Number(row.leaveDays || 0) },
  { title: '加班(小时)', key: 'overtimeHours', width: 100, align: 'right', render: row => Number(row.overtimeHours || 0) },
  {
    title: '操作',
    key: 'actions',
    width: 90,
    fixed: 'right',
    render: row =>
      h(
        NButton,
        { size: 'small', type: 'primary', ghost: true, onClick: () => openDetail(row) },
        { default: () => '明细' }
      )
  }
];

const detailColumns: DataTableColumns<AttendanceDayView> = [
  { title: '日期', key: 'workDate', width: 110 },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  {
    title: '上班打卡',
    key: 'inTime',
    width: 90,
    render: row => (row.inTime ? dayjs(row.inTime).format('HH:mm') : '-')
  },
  {
    title: '下班打卡',
    key: 'outTime',
    width: 90,
    render: row => (row.outTime ? dayjs(row.outTime).format('HH:mm') : '-')
  },
  { title: '迟到(分)', key: 'lateMinutes', width: 90, align: 'right', render: row => row.lateMinutes || '-' },
  { title: '早退(分)', key: 'earlyMinutes', width: 90, align: 'right', render: row => row.earlyMinutes || '-' },
  { title: '缺卡', key: 'missingCount', width: 70, align: 'right', render: row => row.missingCount || '-' },
  { title: '加班(分)', key: 'overtimeMinutes', width: 90, align: 'right', render: row => row.overtimeMinutes || '-' },
  { title: '请假', key: 'leaveDays', width: 70, align: 'right', render: row => Number(row.leaveDays || 0) },
  {
    title: '来源',
    key: 'manualOverride',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.manualOverride ? 'warning' : 'default', ghost: !!row.manualOverride },
        { default: () => (row.manualOverride ? '手工调整' : '系统结算') }
      )
  },
  { title: '备注', key: 'remark', minWidth: 160, ellipsis: { tooltip: true }, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 90,
    fixed: 'right',
    render: row =>
      has('hr:attendance:update')
        ? h(
            NButton,
            { size: 'small', type: 'primary', ghost: true, onClick: () => openAdjust(row) },
            { default: () => '调整考勤' }
          )
        : null
  }
];

const detailUserId = ref('');
const detailPeriod = ref('');
const adjustModal = ref(false);
const adjustSaving = ref(false);
const adjustTarget = ref<AttendanceDayView | null>(null);
const adjustForm = reactive({
  action: 'NORMAL' as AttendanceDayAdjustPayload['action'],
  slotNo: 1,
  inTime: '',
  outTime: '',
  reason: ''
});
const adjustActionOptions: SelectOption[] = [
  { label: '设为正常出勤（清除迟到/缺卡/旷工）', value: 'NORMAL' },
  { label: '补录 / 修改上下班打卡时间', value: 'CLOCK' },
  { label: '设为旷工', value: 'ABSENT' },
  { label: '恢复系统自动结算', value: 'RESET' }
];

function openAdjust(row: AttendanceDayView) {
  adjustTarget.value = row;
  adjustForm.action = row.manualOverride ? 'RESET' : 'NORMAL';
  adjustForm.slotNo = 1;
  adjustForm.inTime = row.inTime ? dayjs(row.inTime).format('HH:mm') : '';
  adjustForm.outTime = row.outTime ? dayjs(row.outTime).format('HH:mm') : '';
  adjustForm.reason = '';
  adjustModal.value = true;
}

async function reloadDetail() {
  if (!detailUserId.value) return;
  detailLoading.value = true;
  const { data, error } = await fetchAttendanceReportDetail(detailUserId.value, detailPeriod.value);
  detailLoading.value = false;
  if (!error && data) detailRows.value = data;
}

async function submitAdjust() {
  if (!adjustTarget.value) return;
  if (!adjustForm.reason.trim()) {
    message.warning('请填写调整原因（必填，留痕审计）');
    return;
  }
  if (adjustForm.action === 'CLOCK' && !adjustForm.inTime.trim() && !adjustForm.outTime.trim()) {
    message.warning('补录/修改打卡时请至少填写上班时间或下班时间');
    return;
  }
  adjustSaving.value = true;
  const { error } = await adjustAttendanceDay({
    userId: detailUserId.value,
    workDate: adjustTarget.value.workDate,
    action: adjustForm.action,
    slotNo: adjustForm.slotNo,
    inTime: adjustForm.inTime.trim() || null,
    outTime: adjustForm.outTime.trim() || null,
    reason: adjustForm.reason.trim()
  });
  adjustSaving.value = false;
  if (!error) {
    message.success('考勤状态已更新，月报与工资考勤数据已同步');
    adjustModal.value = false;
    await Promise.all([reloadDetail(), loadReport()]);
  }
}

async function loadReport() {
  reportLoading.value = true;
  const params: { current: number; size: number; keyword?: string; period?: string } = {
    current: reportQuery.current,
    size: reportQuery.size
  };
  if (reportQuery.keyword) params.keyword = reportQuery.keyword;
  if (reportQuery.period) params.period = reportQuery.period;
  const { data, error } = await fetchAttendanceReport(params);
  reportLoading.value = false;
  if (!error && data) {
    reportRows.value = data.records;
    reportTotal.value = data.total;
  }
}

function searchReport() {
  reportQuery.current = 1;
  loadReport();
}

function resetReport() {
  reportQuery.keyword = '';
  reportQuery.period = dayjs().format('YYYY-MM');
  reportQuery.current = 1;
  loadReport();
}

function onReportPage(page: number) {
  reportQuery.current = page;
  loadReport();
}

function onReportPageSize(size: number) {
  reportQuery.size = size;
  reportQuery.current = 1;
  loadReport();
}

async function recalculate() {
  const period = reportQuery.period || dayjs().format('YYYY-MM');
  recalculating.value = true;
  const res = await recalculateAttendance(period);
  recalculating.value = false;
  if (res.error) return;
  message.success(`已重新结算 ${period} 共 ${res.data || 0} 条日考勤`);
  await loadReport();
}

async function openDetail(row: AttendanceReportRow) {
  const period = reportQuery.period || dayjs().format('YYYY-MM');
  detailUserId.value = row.userId;
  detailPeriod.value = period;
  detailTitle.value = `${row.realName || row.username || ''} · ${period} 考勤明细`;
  detailVisible.value = true;
  detailLoading.value = true;
  detailRows.value = [];
  const { data, error } = await fetchAttendanceReportDetail(row.userId, period);
  detailLoading.value = false;
  if (!error && data) detailRows.value = data;
}

// ---------------- Shifts ----------------
const shifts = ref<ShiftView[]>([]);
const shiftLoading = ref(false);
const shiftModal = ref(false);
const shiftEditing = ref(false);
const shiftSaving = ref(false);
const shiftForm = reactive({
  id: '',
  name: '',
  shiftType: 'FIXED',
  workStart: '09:00',
  workEnd: '18:00',
  segments: [] as ShiftSegment[],
  flexStartMinutes: 0,
  flexEndMinutes: 0,
  workDays: ['1', '2', '3', '4', '5'] as string[],
  color: '#1677ff',
  status: 1,
  sort: 0
});
const workDayOptions = [
  { label: '周一', value: '1' },
  { label: '周二', value: '2' },
  { label: '周三', value: '3' },
  { label: '周四', value: '4' },
  { label: '周五', value: '5' },
  { label: '周六', value: '6' },
  { label: '周日', value: '7' }
];

const shiftColumns: DataTableColumns<ShiftView> = [
  { title: '班次名称', key: 'name', minWidth: 180 },
  {
    title: '类型',
    key: 'shiftType',
    width: 90,
    render: row =>
      ({ FIXED: '固定班次', FLEX: '弹性班次', FREE: '自由打卡' })[row.shiftType] || row.shiftType
  },
  {
    title: '打卡时间',
    key: 'time',
    minWidth: 240,
    render: row =>
      row.segments && row.segments.length > 1
        ? row.segments.map((seg, index) => `第${index + 1}段 ${seg.start}-${seg.end}`).join('；')
        : `${row.workStart}-${row.workEnd}`
  },
  {
    title: '弹性',
    key: 'flex',
    width: 140,
    render: row => `上班 ${row.flexStartMinutes || 0} 分 / 下班 ${row.flexEndMinutes || 0} 分`
  },
  {
    title: '工作日',
    key: 'workDays',
    width: 180,
    render: row => {
      const map: Record<string, string> = { '1': '一', '2': '二', '3': '三', '4': '四', '5': '五', '6': '六', '7': '日' };
      return (row.workDays || '')
        .split(',')
        .filter(Boolean)
        .map(day => map[day] || day)
        .join('、');
    }
  },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 140,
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
                disabled: !has('hr:attendance:update'),
                onClick: () => openShiftEdit(row)
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => removeShift(row.id) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('hr:attendance:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该班次？'
              }
            )
          ]
        }
      )
  }
];

async function loadShifts() {
  shiftLoading.value = true;
  const { data, error } = await fetchShifts();
  shiftLoading.value = false;
  if (!error && data) shifts.value = data;
}

function openShiftCreate() {
  Object.assign(shiftForm, {
    id: '',
    name: '',
    shiftType: 'FIXED',
    workStart: '09:00',
    workEnd: '18:00',
    segments: [],
    flexStartMinutes: 0,
    flexEndMinutes: 0,
    workDays: ['1', '2', '3', '4', '5'],
    color: '#1677ff',
    status: 1,
    sort: 0
  });
  shiftEditing.value = false;
  shiftModal.value = true;
}

function openShiftEdit(row: ShiftView) {
  Object.assign(shiftForm, {
    id: row.id,
    name: row.name,
    shiftType: row.shiftType,
    workStart: row.workStart,
    workEnd: row.workEnd,
    segments: row.segments && row.segments.length > 1 ? row.segments.map(seg => ({ ...seg })) : [],
    flexStartMinutes: row.flexStartMinutes || 0,
    flexEndMinutes: row.flexEndMinutes || 0,
    workDays: (row.workDays || '1,2,3,4,5').split(',').filter(Boolean),
    color: row.color || '#1677ff',
    status: row.status,
    sort: row.sort || 0
  });
  shiftEditing.value = true;
  shiftModal.value = true;
}

function addSegment() {
  const last = shiftForm.segments[shiftForm.segments.length - 1];
  shiftForm.segments.push({ start: last ? last.end : '09:00', end: last ? last.end : '18:00' });
}

function removeSegment(index: number) {
  shiftForm.segments.splice(index, 1);
}

async function submitShift() {
  if (!shiftForm.name.trim()) {
    message.warning('请填写班次名称');
    return;
  }
  const timePattern = /^([01]\d|2[0-3]):[0-5]\d$/;
  if (!timePattern.test(shiftForm.workStart) || !timePattern.test(shiftForm.workEnd)) {
    message.warning('时间格式应为 HH:mm');
    return;
  }
  const segments = shiftForm.segments.filter(seg => timePattern.test(seg.start) && timePattern.test(seg.end));
  if (segments.length !== shiftForm.segments.length) {
    message.warning('多段卡时间格式应为 HH:mm');
    return;
  }
  if (shiftForm.workDays.length === 0) {
    message.warning('请至少选择一个工作日');
    return;
  }
  const payload: ShiftPayload = {
    name: shiftForm.name.trim(),
    shiftType: shiftForm.shiftType,
    workStart: shiftForm.workStart,
    workEnd: shiftForm.workEnd,
    segments: segments.length > 1 ? segments : [],
    flexStartMinutes: shiftForm.flexStartMinutes || 0,
    flexEndMinutes: shiftForm.flexEndMinutes || 0,
    workDays: shiftForm.workDays.join(','),
    color: shiftForm.color,
    status: shiftForm.status,
    sort: shiftForm.sort || 0
  };
  shiftSaving.value = true;
  const res = shiftEditing.value ? await updateShift(shiftForm.id, payload) : await createShift(payload);
  shiftSaving.value = false;
  if (res.error) return;
  message.success('班次已保存');
  shiftModal.value = false;
  await loadShifts();
}

async function removeShift(id: string) {
  const res = await deleteShift(id);
  if (res.error) return;
  message.success('班次已删除');
  await loadShifts();
}

// ---------------- Groups ----------------
const groups = ref<AttendanceGroupView[]>([]);
const groupLoading = ref(false);
const groupModal = ref(false);
const groupEditing = ref(false);
const groupSaving = ref(false);
const groupForm = reactive({
  id: '',
  name: '',
  shiftId: null as string | null,
  clockMethods: ['WIFI', 'FIELD'] as string[],
  wifiSsids: '',
  wifiBssids: '',
  allowedIpCidrs: '',
  locations: [] as ClockLocation[],
  fieldEnabled: true,
  fieldNeedReason: true,
  lateGraceMinutes: 0,
  earlyGraceMinutes: 0,
  lateDeductEnabled: false,
  lateDeductMode: 'PER_TIME',
  lateDeductAmount: 0,
  lateDeductFreeCount: 0,
  lateDeductCap: 0,
  overtimeEnabled: true,
  overtimeThresholdMinutes: 30,
  allowMakeup: true,
  isDefault: false,
  status: 1,
  sort: 0,
  userIds: [] as string[]
});
const methodOptions = [
  { label: 'Wi-Fi 打卡', value: 'WIFI' },
  { label: '定位打卡', value: 'LOCATION' },
  { label: '外勤打卡', value: 'FIELD' }
];
const lateDeductModeOptions: SelectOption[] = [
  { label: '按次扣款（元/次）', value: 'PER_TIME' },
  { label: '按分钟扣款（元/分钟）', value: 'PER_MINUTE' }
];
const shiftOptions = computed<SelectOption[]>(() =>
  shifts.value.map(shift => ({ label: `${shift.name}（${shift.workStart}-${shift.workEnd}）`, value: shift.id }))
);

const groupColumns: DataTableColumns<AttendanceGroupView> = [
  {
    title: '考勤组',
    key: 'name',
    minWidth: 160,
    render: row =>
      h(
        NSpace,
        { size: 6, align: 'center' },
        {
          default: () => [
            row.name,
            row.isDefault ? h(NTag, { size: 'small', type: 'primary' }, { default: () => '默认' }) : null
          ]
        }
      )
  },
  { title: '班次', key: 'shiftName', minWidth: 140, render: row => row.shiftName || '-' },
  {
    title: '打卡方式',
    key: 'clockMethods',
    minWidth: 180,
    render: row =>
      (row.clockMethods || [])
        .map(method => ({ WIFI: 'Wi-Fi', LOCATION: '定位', FIELD: '外勤' })[method] || method)
        .join(' / ')
  },
  {
    title: '规则',
    key: 'rules',
    minWidth: 240,
    render: row =>
      `迟到宽限 ${row.lateGraceMinutes || 0} 分；早退宽限 ${row.earlyGraceMinutes || 0} 分；` +
      `${row.lateDeductEnabled ? (row.lateDeductMode === 'PER_MINUTE' ? `迟到扣 ${row.lateDeductAmount || 0} 元/分钟` : `迟到扣 ${row.lateDeductAmount || 0} 元/次${row.lateDeductFreeCount ? `（每月免 ${row.lateDeductFreeCount} 次）` : ''}`) : '不扣迟到款'}；` +
      `${row.allowMakeup ? '允许补卡' : '禁止补卡'}；${row.overtimeEnabled ? `加班起算 ${row.overtimeThresholdMinutes || 30} 分` : '不计加班'}`
  },
  { title: '人数', key: 'memberCount', width: 80, align: 'right' },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 140,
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
                disabled: !has('hr:attendance:update'),
                onClick: () => openGroupEdit(row)
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => removeGroup(row.id) },
              {
                trigger: () =>
                  h(
                    NButton,
                    {
                      size: 'small',
                      type: 'error',
                      ghost: true,
                      disabled: !has('hr:attendance:delete') || row.isDefault
                    },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该考勤组？'
              }
            )
          ]
        }
      )
  }
];

async function loadGroups() {
  groupLoading.value = true;
  const { data, error } = await fetchAttendanceGroups();
  groupLoading.value = false;
  if (!error && data) groups.value = data;
}

function openGroupCreate() {
  Object.assign(groupForm, {
    id: '',
    name: '',
    shiftId: shifts.value[0]?.id || null,
    clockMethods: ['WIFI', 'FIELD'],
    wifiSsids: '',
    wifiBssids: '',
    allowedIpCidrs: '',
    locations: [],
    fieldEnabled: true,
    fieldNeedReason: true,
    lateGraceMinutes: 0,
    earlyGraceMinutes: 0,
    lateDeductEnabled: false,
    lateDeductMode: 'PER_TIME',
    lateDeductAmount: 0,
    lateDeductFreeCount: 0,
    lateDeductCap: 0,
    overtimeEnabled: true,
    overtimeThresholdMinutes: 30,
    allowMakeup: true,
    isDefault: groups.value.length === 0,
    status: 1,
    sort: 0,
    userIds: []
  });
  groupEditing.value = false;
  groupModal.value = true;
}

function openGroupEdit(row: AttendanceGroupView) {
  Object.assign(groupForm, {
    id: row.id,
    name: row.name,
    shiftId: row.shiftId,
    clockMethods: [...(row.clockMethods || [])],
    wifiSsids: row.wifiSsids || '',
    wifiBssids: row.wifiBssids || '',
    allowedIpCidrs: row.allowedIpCidrs || '',
    locations: (row.locations || []).map(loc => ({ ...loc })),
    fieldEnabled: row.fieldEnabled,
    fieldNeedReason: row.fieldNeedReason,
    lateGraceMinutes: row.lateGraceMinutes || 0,
    earlyGraceMinutes: row.earlyGraceMinutes || 0,
    lateDeductEnabled: Boolean(row.lateDeductEnabled),
    lateDeductMode: row.lateDeductMode || 'PER_TIME',
    lateDeductAmount: Number(row.lateDeductAmount || 0),
    lateDeductFreeCount: Number(row.lateDeductFreeCount || 0),
    lateDeductCap: Number(row.lateDeductCap || 0),
    overtimeEnabled: row.overtimeEnabled,
    overtimeThresholdMinutes: row.overtimeThresholdMinutes || 30,
    allowMakeup: row.allowMakeup,
    isDefault: row.isDefault,
    status: row.status,
    sort: row.sort || 0,
    userIds: [...(row.userIds || [])]
  });
  groupEditing.value = true;
  groupModal.value = true;
}

function addLocation() {
  groupForm.locations.push({ name: '', address: '', latitude: 36.67, longitude: 117.0, radius: 200 });
}

function removeLocation(index: number) {
  groupForm.locations.splice(index, 1);
}

async function submitGroup() {
  if (!groupForm.name.trim()) {
    message.warning('请填写考勤组名称');
    return;
  }
  if (groupForm.clockMethods.length === 0) {
    message.warning('请至少选择一种打卡方式');
    return;
  }
  if (
    groupForm.clockMethods.includes('WIFI') &&
    !groupForm.wifiSsids.trim() &&
    !groupForm.wifiBssids.trim() &&
    !groupForm.allowedIpCidrs.trim()
  ) {
    message.warning('开启 Wi-Fi 打卡时，请至少填写允许的 SSID、BSSID 或出口 IP');
    return;
  }
  if (groupForm.clockMethods.includes('LOCATION') && groupForm.locations.length === 0) {
    message.warning('开启定位打卡时，请至少配置一个打卡地点');
    return;
  }
  if (groupForm.lateDeductEnabled && Number(groupForm.lateDeductAmount || 0) <= 0) {
    message.warning('请填写大于 0 的迟到扣款金额');
    return;
  }
  for (const loc of groupForm.locations) {
    if (!loc.name.trim()) {
      message.warning('打卡地点名称不能为空');
      return;
    }
    if (loc.latitude == null || loc.longitude == null || Number.isNaN(loc.latitude) || Number.isNaN(loc.longitude)) {
      message.warning('打卡地点需要填写经纬度');
      return;
    }
  }
  const payload: AttendanceGroupPayload = {
    name: groupForm.name.trim(),
    shiftId: groupForm.shiftId,
    clockMethods: groupForm.clockMethods,
    wifiSsids: groupForm.wifiSsids || null,
    wifiBssids: groupForm.wifiBssids || null,
    allowedIpCidrs: groupForm.allowedIpCidrs || null,
    locations: groupForm.locations,
    fieldEnabled: groupForm.fieldEnabled,
    fieldNeedReason: groupForm.fieldNeedReason,
    lateGraceMinutes: groupForm.lateGraceMinutes || 0,
    earlyGraceMinutes: groupForm.earlyGraceMinutes || 0,
    lateDeductEnabled: groupForm.lateDeductEnabled,
    lateDeductMode: groupForm.lateDeductMode,
    lateDeductAmount: Number(groupForm.lateDeductAmount || 0),
    lateDeductFreeCount: Number(groupForm.lateDeductFreeCount || 0),
    lateDeductCap: Number(groupForm.lateDeductCap || 0),
    overtimeEnabled: groupForm.overtimeEnabled,
    overtimeThresholdMinutes: groupForm.overtimeThresholdMinutes || 30,
    allowMakeup: groupForm.allowMakeup,
    isDefault: groupForm.isDefault,
    status: groupForm.status,
    sort: groupForm.sort || 0,
    userIds: groupForm.userIds
  };
  groupSaving.value = true;
  const res = groupEditing.value
    ? await updateAttendanceGroup(groupForm.id, payload)
    : await createAttendanceGroup(payload);
  groupSaving.value = false;
  if (res.error) return;
  message.success('考勤组已保存');
  groupModal.value = false;
  await loadGroups();
}

async function removeGroup(id: string) {
  const res = await deleteAttendanceGroup(id);
  if (res.error) return;
  message.success('考勤组已删除');
  await loadGroups();
}

// ---------------- Holidays ----------------
const holidayYear = ref(dayjs().year());
const holidays = ref<HolidayView[]>([]);
const holidaySaving = ref(false);
const holidayForm = reactive({
  date: null as number | null,
  name: '',
  type: 'HOLIDAY'
});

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

// ---------------- Applications ----------------
const applyLoading = ref(false);
const applyRows = ref<AttendanceApplyView[]>([]);
const applyTotal = ref(0);
const applyQuery = reactive({
  current: 1,
  size: 10,
  status: null as string | null,
  applyType: null as string | null,
  month: dayjs().format('YYYY-MM') as string | null,
  keyword: ''
});

const applyColumns: DataTableColumns<AttendanceApplyView> = [
  {
    title: '员工',
    key: 'employee',
    minWidth: 150,
    render: row => `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  {
    title: '类型',
    key: 'applyType',
    width: 90,
    render: row => applyTypeLabels[row.applyType] || row.applyType
  },
  { title: '日期', key: 'applyDate', width: 110 },
  {
    title: '时间 / 时长',
    key: 'time',
    minWidth: 190,
    render: row => {
      const parts: string[] = [];
      if (row.startTime) parts.push(dayjs(row.startTime).format('MM-DD HH:mm'));
      if (row.endTime) parts.push(dayjs(row.endTime).format('MM-DD HH:mm'));
      if (row.duration) parts.push(`${row.duration} 小时`);
      if (row.clockType) parts.push(row.clockType === 'IN' ? '上班卡' : '下班卡');
      return parts.join(' ~ ') || '-';
    }
  },
  { title: '理由', key: 'reason', minWidth: 200, ellipsis: { tooltip: true } },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: applyStatusTypes[row.status] || 'default' },
        { default: () => applyStatusLabels[row.status] || row.status }
      )
  },
  {
    title: '申请时间',
    key: 'createdAt',
    width: 160,
    render: row => (row.createdAt ? dayjs(row.createdAt).format('YYYY-MM-DD HH:mm') : '-')
  },
  {
    title: '审批操作',
    key: 'decision',
    width: 150,
    render: row => {
      if (row.status !== 'PENDING') return '-';
      if (!row.canApprove) {
        return h('span', { style: 'color:#9ca3af;font-size:12px' }, '待指定审批人处理');
      }
      return h(
        NSpace,
        { size: 6 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'success', onClick: () => openApplyDecision(row, true) },
              { default: () => '通过' }
            ),
            h(
              NButton,
              { size: 'small', type: 'error', ghost: true, onClick: () => openApplyDecision(row, false) },
              { default: () => '驳回' }
            )
          ]
        }
      );
    }
  }
];

const applyDecideModal = ref(false);
const applyDecideSaving = ref(false);
const applyDecideTarget = ref<AttendanceApplyView | null>(null);
const applyDecideApproved = ref(true);
const applyDecideComment = ref('');

function openApplyDecision(row: AttendanceApplyView, approved: boolean) {
  applyDecideTarget.value = row;
  applyDecideApproved.value = approved;
  applyDecideComment.value = '';
  applyDecideModal.value = true;
}

async function submitApplyDecision() {
  if (!applyDecideTarget.value) return;
  if (!applyDecideApproved.value && !applyDecideComment.value.trim()) {
    message.warning('驳回时请填写驳回原因');
    return;
  }
  applyDecideSaving.value = true;
  const id = applyDecideTarget.value.id;
  const { error } = applyDecideApproved.value
    ? await approveAttendanceApply(id, applyDecideComment.value.trim())
    : await rejectAttendanceApply(id, applyDecideComment.value.trim());
  applyDecideSaving.value = false;
  if (!error) {
    message.success(applyDecideApproved.value ? '已通过，考勤结果已自动重算' : '已驳回该申请');
    applyDecideModal.value = false;
    await Promise.all([loadApplies(), loadReport()]);
  }
}

async function loadApplies() {
  applyLoading.value = true;
  const params: {
    current: number;
    size: number;
    status?: string;
    applyType?: string;
    month?: string;
    keyword?: string;
  } = { current: applyQuery.current, size: applyQuery.size };
  if (applyQuery.status) params.status = applyQuery.status;
  if (applyQuery.applyType) params.applyType = applyQuery.applyType;
  if (applyQuery.month) params.month = applyQuery.month;
  if (applyQuery.keyword) params.keyword = applyQuery.keyword;
  const { data, error } = await fetchAttendanceApplies(params);
  applyLoading.value = false;
  if (!error && data) {
    applyRows.value = data.records;
    applyTotal.value = data.total;
  }
}

function searchApplies() {
  applyQuery.current = 1;
  loadApplies();
}

function onApplyPage(page: number) {
  applyQuery.current = page;
  loadApplies();
}

async function revokeApply(row: AttendanceApplyView) {
  const res = await cancelAttendanceApply(row.id);
  if (res.error) return;
  message.success('已撤销');
  await loadApplies();
}

// ---------------- Legacy monthly summary ----------------
const loading = ref(false);
const rows = ref<AttendanceView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  period: dayjs().format('YYYY-MM') as string | null
});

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

async function aggregate() {
  const period = query.period || dayjs().format('YYYY-MM');
  const res = await aggregateAttendance(period);
  if (res.error) return;
  message.success(`已汇总 ${res.data || 0} 人的 ${period} 考勤`);
  await load();
}

onMounted(async () => {
  await Promise.all([loadUsers(), loadReport(), loadShifts(), loadGroups(), loadHolidays(), loadApplies(), load()]);
});
</script>

<template>
  <div class="p-16px">
    <NTabs v-model:value="activeTab" type="line" animated>
      <NTabPane name="report" tab="考勤报表">
        <NCard :bordered="false" class="card-wrapper">
          <div class="mb-16px flex flex-wrap items-center gap-12px">
            <NInput
              v-model:value="reportQuery.keyword"
              class="w-220px"
              placeholder="员工姓名 / 用户名"
              clearable
              @keyup.enter="searchReport"
            />
            <NInput v-model:value="reportQuery.period" class="w-140px" placeholder="YYYY-MM" clearable />
            <NButton type="primary" @click="searchReport">查询</NButton>
            <NButton @click="resetReport">重置</NButton>
            <div class="flex-1"></div>
            <NButton secondary type="primary" :loading="recalculating" @click="recalculate">重新结算</NButton>
            <NButton @click="loadReport">刷新</NButton>
          </div>
          <NAlert type="info" :bordered="false" class="mb-12px">
            报表按考勤组班次、打卡流水、已通过请假与补卡/加班/外出/出差申请自动结算；数据有变动时可点击“重新结算”。
          </NAlert>
          <NDataTable
            :columns="reportColumns"
            :data="reportRows"
            :loading="reportLoading"
            :row-key="row => row.userId"
            :pagination="false"
            :scroll-x="1300"
          />
          <div class="mt-16px flex justify-end">
            <NPagination
              :page="reportQuery.current"
              :page-size="reportQuery.size"
              :item-count="reportTotal"
              :page-sizes="[10, 20, 50]"
              show-size-picker
              @update:page="onReportPage"
              @update:page-size="onReportPageSize"
            />
          </div>
        </NCard>
      </NTabPane>

      <NTabPane name="groups" tab="考勤组">
        <NCard :bordered="false" class="card-wrapper">
          <div class="mb-16px flex items-center gap-12px">
            <NAlert type="info" :bordered="false" class="flex-1">
              考勤组绑定班次、打卡方式（Wi-Fi / 定位 / 外勤）和人员；未加入任何考勤组的员工使用默认考勤组。
            </NAlert>
            <NButton type="primary" :disabled="!has('hr:attendance:create')" @click="openGroupCreate">新增考勤组</NButton>
          </div>
          <NDataTable
            :columns="groupColumns"
            :data="groups"
            :loading="groupLoading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1200"
          />
        </NCard>
      </NTabPane>

      <NTabPane name="shifts" tab="班次">
        <NCard :bordered="false" class="card-wrapper">
          <div class="mb-16px flex items-center gap-12px">
            <NAlert type="info" :bordered="false" class="flex-1">
              固定/弹性班次支持多段卡（最多 3 段，每段上下班各打一次卡）；自由打卡只记录上下班时间，不判迟到早退。
            </NAlert>
            <NButton type="primary" :disabled="!has('hr:attendance:create')" @click="openShiftCreate">新增班次</NButton>
          </div>
          <NDataTable
            :columns="shiftColumns"
            :data="shifts"
            :loading="shiftLoading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1100"
          />
        </NCard>
      </NTabPane>

      <NTabPane name="applies" tab="补卡 / 加班 / 外出 / 出差">
        <NCard :bordered="false" class="card-wrapper">
          <div class="mb-16px flex flex-wrap items-center gap-12px">
            <NInput
              v-model:value="applyQuery.keyword"
              class="w-220px"
              placeholder="单号 / 理由"
              clearable
              @keyup.enter="searchApplies"
            />
            <NSelect
              v-model:value="applyQuery.applyType"
              class="w-140px"
              placeholder="申请类型"
              clearable
              :options="Object.entries(applyTypeLabels).map(([value, label]) => ({ label, value }))"
            />
            <NSelect
              v-model:value="applyQuery.status"
              class="w-140px"
              placeholder="状态"
              clearable
              :options="Object.entries(applyStatusLabels).map(([value, label]) => ({ label, value }))"
            />
            <NInput v-model:value="applyQuery.month" class="w-140px" placeholder="YYYY-MM" clearable />
            <NButton type="primary" @click="searchApplies">查询</NButton>
            <NButton @click="loadApplies">刷新</NButton>
          </div>
          <NDataTable
            :columns="applyColumns"
            :data="applyRows"
            :loading="applyLoading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1100"
          />
          <div class="mt-16px flex justify-end">
            <NPagination
              :page="applyQuery.current"
              :page-size="applyQuery.size"
              :item-count="applyTotal"
              :page-sizes="[10, 20, 50]"
              show-size-picker
              @update:page="onApplyPage"
            />
          </div>
        </NCard>
      </NTabPane>

      <NTabPane name="holidays" tab="节假日 / 调休">
        <NCard :bordered="false" class="card-wrapper">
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
      </NTabPane>

      <NTabPane name="legacy" tab="月度汇总">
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
      </NTabPane>
    </NTabs>

    <!-- Report detail -->
    <NModal v-model:show="detailVisible" preset="card" :title="detailTitle" style="width: 1120px">
      <NDataTable
        :columns="detailColumns"
        :data="detailRows"
        :loading="detailLoading"
        :row-key="row => row.workDate"
        :pagination="false"
        size="small"
        :scroll-x="1260"
      />
    </NModal>

    <!-- Admin adjust daily attendance -->
    <NModal v-model:show="adjustModal" preset="card" title="调整员工考勤状态" style="width: 560px">
      <NForm label-placement="left" label-width="100">
        <NFormItem label="员工 / 日期">
          <span>{{ detailTitle.split(' · ')[0] }} · {{ adjustTarget?.workDate }}</span>
        </NFormItem>
        <NFormItem label="调整方式">
          <NSelect v-model:value="adjustForm.action" :options="adjustActionOptions" />
        </NFormItem>
        <template v-if="adjustForm.action === 'CLOCK'">
          <NFormItem label="打卡时段">
            <NInputNumber v-model:value="adjustForm.slotNo" :min="1" :max="3" style="width: 100%" />
          </NFormItem>
          <NFormItem label="上班时间">
            <NInput v-model:value="adjustForm.inTime" placeholder="格式 HH:mm，如 09:00（可留空）" clearable />
          </NFormItem>
          <NFormItem label="下班时间">
            <NInput v-model:value="adjustForm.outTime" placeholder="格式 HH:mm，如 18:00（凌晨自动算次日）" clearable />
          </NFormItem>
          <NAlert type="info" :bordered="false" class="mb-12px">
            保存后会写入管理员修正打卡并按班次重新计算当天的迟到、早退与缺卡状态。
          </NAlert>
        </template>
        <NFormItem label="调整原因">
          <NInput
            v-model:value="adjustForm.reason"
            type="textarea"
            :rows="3"
            placeholder="必填，例如：客户现场出差已由行政核实 / 指纹机故障统一修正"
          />
        </NFormItem>
      </NForm>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="adjustModal = false">取消</NButton>
          <NButton type="primary" :loading="adjustSaving" @click="submitAdjust">确认保存</NButton>
        </NSpace>
      </template>
    </NModal>

    <!-- Admin decide attendance apply -->
    <NModal
      v-model:show="applyDecideModal"
      preset="card"
      :title="applyDecideApproved ? '通过考勤申请' : '驳回考勤申请'"
      style="width: 520px"
    >
      <div v-if="applyDecideTarget" class="mb-16px text-14px">
        <div>
          员工：{{ applyDecideTarget.realName || applyDecideTarget.username }} · 日期：{{ applyDecideTarget.applyDate }}
        </div>
        <div class="mt-6px">理由：{{ applyDecideTarget.reason }}</div>
      </div>
      <NInput
        v-model:value="applyDecideComment"
        type="textarea"
        :rows="3"
        :placeholder="applyDecideApproved ? '审批意见（选填）' : '请填写驳回原因（必填）'"
      />
      <template #footer>
        <NSpace justify="end">
          <NButton @click="applyDecideModal = false">取消</NButton>
          <NButton :type="applyDecideApproved ? 'success' : 'error'" :loading="applyDecideSaving" @click="submitApplyDecision">
            {{ applyDecideApproved ? '确认通过' : '确认驳回' }}
          </NButton>
        </NSpace>
      </template>
    </NModal>

    <!-- Shift modal -->
    <NModal v-model:show="shiftModal" preset="card" :title="shiftEditing ? '编辑班次' : '新增班次'" style="width: 760px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="班次名称" required>
              <NInput v-model:value="shiftForm.name" placeholder="例如：早班 09:00-18:00" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="班次类型">
              <NSelect
                v-model:value="shiftForm.shiftType"
                :options="[
                  { label: '固定班次', value: 'FIXED' },
                  { label: '弹性班次', value: 'FLEX' },
                  { label: '自由打卡', value: 'FREE' }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="上班时间" required>
              <NInput v-model:value="shiftForm.workStart" placeholder="09:00" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="下班时间" required>
              <NInput v-model:value="shiftForm.workEnd" placeholder="18:00" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="上班弹性(分钟)">
              <NInputNumber v-model:value="shiftForm.flexStartMinutes" class="w-full" :min="0" :max="240" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="下班弹性(分钟)">
              <NInputNumber v-model:value="shiftForm.flexEndMinutes" class="w-full" :min="0" :max="240" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="工作日">
          <NCheckboxGroup v-model:value="shiftForm.workDays">
            <NSpace>
              <NCheckbox v-for="day in workDayOptions" :key="day.value" :value="day.value" :label="day.label" />
            </NSpace>
          </NCheckboxGroup>
        </NFormItem>
        <NFormItem label="多段卡">
          <div class="w-full">
            <div v-for="(seg, index) in shiftForm.segments" :key="index" class="mb-8px flex items-center gap-8px">
              <span class="w-50px text-13px text-gray-500">第{{ index + 1 }}段</span>
              <NInput v-model:value="seg.start" class="w-110px" placeholder="09:00" />
              <span>至</span>
              <NInput v-model:value="seg.end" class="w-110px" placeholder="12:00" />
              <NButton size="small" quaternary type="error" @click="removeSegment(index)">移除</NButton>
            </div>
            <NButton size="small" dashed :disabled="shiftForm.segments.length >= 3" @click="addSegment">
              + 添加打卡时段
            </NButton>
            <span class="ml-8px text-12px text-gray-400">留空则按上下班时间单段打卡；最多 3 段</span>
          </div>
        </NFormItem>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="状态">
              <NSwitch v-model:value="shiftForm.status" :checked-value="1" :unchecked-value="0" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="排序">
              <NInputNumber v-model:value="shiftForm.sort" class="w-full" :min="0" />
            </NFormItem>
          </NGi>
        </NGrid>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="shiftModal = false">取消</NButton>
          <NButton type="primary" :loading="shiftSaving" @click="submitShift">保存</NButton>
        </div>
      </template>
    </NModal>

    <!-- Group modal -->
    <NModal v-model:show="groupModal" preset="card" :title="groupEditing ? '编辑考勤组' : '新增考勤组'" style="width: 860px">
      <NForm label-placement="left" label-width="120">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="考勤组名称" required>
              <NInput v-model:value="groupForm.name" placeholder="例如：总部考勤组" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="绑定班次">
              <NSelect v-model:value="groupForm.shiftId" :options="shiftOptions" clearable placeholder="默认使用第一个启用班次" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="打卡方式" required>
          <NCheckboxGroup v-model:value="groupForm.clockMethods">
            <NSpace>
              <NCheckbox v-for="item in methodOptions" :key="item.value" :value="item.value" :label="item.label" />
            </NSpace>
          </NCheckboxGroup>
        </NFormItem>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="允许 SSID">
              <NInput v-model:value="groupForm.wifiSsids" type="textarea" :rows="2" placeholder="多个用逗号分隔，App 端读取" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="允许 BSSID">
              <NInput v-model:value="groupForm.wifiBssids" type="textarea" :rows="2" placeholder="多个用逗号分隔，App 端读取" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="出口 IP / CIDR">
          <NInput
            v-model:value="groupForm.allowedIpCidrs"
            type="textarea"
            :rows="2"
            placeholder="多个用逗号分隔，例如 1.2.3.0/24,5.6.7.8/32"
          />
        </NFormItem>
        <NFormItem label="打卡地点">
          <div class="w-full">
            <div v-for="(loc, index) in groupForm.locations" :key="index" class="mb-8px flex flex-wrap items-center gap-8px">
              <NInput v-model:value="loc.name" class="w-140px" placeholder="地点名称" />
              <NInput v-model:value="loc.address" class="w-200px" placeholder="地址（选填）" />
              <NInputNumber v-model:value="loc.latitude" class="w-130px" :precision="6" placeholder="纬度" />
              <NInputNumber v-model:value="loc.longitude" class="w-130px" :precision="6" placeholder="经度" />
              <NInputNumber v-model:value="loc.radius" class="w-100px" :min="10" :max="5000" placeholder="半径m" />
              <NButton size="small" quaternary type="error" @click="removeLocation(index)">移除</NButton>
            </div>
            <NButton size="small" dashed @click="addLocation">+ 添加打卡地点</NButton>
            <span class="ml-8px text-12px text-gray-400">员工定位在任一点半径内即可打卡</span>
          </div>
        </NFormItem>
        <NGrid :cols="3" :x-gap="16">
          <NGi>
            <NFormItem label="迟到宽限(分)">
              <NInputNumber v-model:value="groupForm.lateGraceMinutes" class="w-full" :min="0" :max="240" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="早退宽限(分)">
              <NInputNumber v-model:value="groupForm.earlyGraceMinutes" class="w-full" :min="0" :max="240" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="加班起算(分)">
              <NInputNumber v-model:value="groupForm.overtimeThresholdMinutes" class="w-full" :min="0" :max="480" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="3" :x-gap="16">
          <NGi>
            <NFormItem label="迟到扣款">
              <NSwitch v-model:value="groupForm.lateDeductEnabled" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="扣款方式">
              <NSelect
                v-model:value="groupForm.lateDeductMode"
                class="w-full"
                :options="lateDeductModeOptions"
                :disabled="!groupForm.lateDeductEnabled"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem :label="groupForm.lateDeductMode === 'PER_MINUTE' ? '金额(元/分钟)' : '金额(元/次)'">
              <NInputNumber
                v-model:value="groupForm.lateDeductAmount"
                class="w-full"
                :min="0"
                :max="99999"
                :precision="2"
                :disabled="!groupForm.lateDeductEnabled"
              />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="每月免扣次数">
              <NInputNumber
                v-model:value="groupForm.lateDeductFreeCount"
                class="w-full"
                :min="0"
                :max="31"
                :disabled="!groupForm.lateDeductEnabled || groupForm.lateDeductMode === 'PER_MINUTE'"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="每月扣款封顶(元)">
              <NInputNumber
                v-model:value="groupForm.lateDeductCap"
                class="w-full"
                :min="0"
                :max="999999"
                :precision="2"
                :disabled="!groupForm.lateDeductEnabled"
              />
            </NFormItem>
          </NGi>
        </NGrid>
        <div class="mb-12px text-12px text-gray-500">
          迟到扣款按员工所属考勤组规则计算，生成工资单时写入“迟到扣款”：按次扣款 = 超出免扣次数的迟到次数 × 金额（一天多段迟到按次累加）；按分钟扣款 = 迟到分钟 × 金额；封顶填 0 表示不封顶。
          已启用迟到扣款的考勤组，其员工在绩效考核中的“迟到次数/迟到分钟”指标将不再重复计分。
        </div>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="外勤打卡">
              <NSpace>
                <NSwitch v-model:value="groupForm.fieldEnabled" />
                <NCheckbox v-model:checked="groupForm.fieldNeedReason" label="外勤必填理由" :disabled="!groupForm.fieldEnabled" />
              </NSpace>
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="其他规则">
              <NSpace>
                <NCheckbox v-model:checked="groupForm.allowMakeup" label="允许补卡" />
                <NCheckbox v-model:checked="groupForm.overtimeEnabled" label="计算加班" />
                <NCheckbox v-model:checked="groupForm.isDefault" label="默认考勤组" />
              </NSpace>
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="考勤组人员">
          <NSelect
            v-model:value="groupForm.userIds"
            class="w-full"
            multiple
            filterable
            :options="userOptions"
            placeholder="不选则仅作为默认考勤组；选择后这些员工归属该组"
            :max-tag-count="6"
          />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="groupModal = false">取消</NButton>
          <NButton type="primary" :loading="groupSaving" @click="submitGroup">保存</NButton>
        </div>
      </template>
    </NModal>

    <!-- Legacy edit modal -->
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
