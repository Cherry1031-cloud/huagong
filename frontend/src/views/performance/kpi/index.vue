<script setup lang="ts">
import { h, onMounted, ref } from 'vue';
import {
  NButton,
  NCard,
  NDataTable,
  NDrawer,
  NDrawerContent,
  NInput,
  NInputNumber,
  NModal,
  NPopconfirm,
  NSpace,
  NSwitch,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import {
  confirmAllKpiSummaries,
  confirmKpiSummary,
  fetchKpiMetrics,
  fetchKpiSummaries,
  fetchKpiSummary,
  fetchKpiTargets,
  generateKpi,
  lockAllKpiSummaries,
  lockKpiSummary,
  saveKpiTarget,
  submitKpiApproval,
  updateKpiMetric
,
  withdrawKpiApproval} from '@/service/api';
import type { PerformanceMetric, PerformanceScore, PerformanceSummary } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({ name: 'PerformanceKpi' });

const message = useMessage();
const { has } = usePermission();
const period = ref(dayjs().format('YYYY-MM'));
const metrics = ref<PerformanceMetric[]>([]);
const summaries = ref<PerformanceSummary[]>([]);
const loading = ref(false);
const generating = ref(false);
const detailVisible = ref(false);
const detail = ref<PerformanceSummary | null>(null);
const targetVisible = ref(false);
const targetEmployee = ref<PerformanceSummary | null>(null);
const targetValues = ref<Record<string, number>>({});
const targetSaving = ref(false);

const attendanceCodes = new Set([
  'ABSENT_DAYS', 'ATTENDANCE_DAYS', 'LATE_COUNT', 'LATE_MINUTES', 'EARLY_COUNT',
  'EARLY_MINUTES', 'MISSING_COUNT', 'OVERTIME_HOURS', 'LEAVE_DAYS'
]);

function metricCategory(row: PerformanceMetric) {
  if (attendanceCodes.has(row.code)) return { label: '考勤指标', type: 'warning' as const };
  if (row.salesOnly || row.code === 'CONTRACT_AMOUNT' || row.code === 'CONTRACT_COUNT'
      || row.code === 'RECEIPT_AMOUNT' || row.code === 'COMMISSION_AMOUNT') {
    return { label: '业绩指标', type: 'success' as const };
  }
  return { label: '过程指标', type: 'info' as const };
}

const metricColumns: DataTableColumns<PerformanceMetric> = [
  { title: '指标', key: 'name', minWidth: 130 },
  {
    title: '类别',
    key: 'category',
    width: 100,
    render: row => {
      const cat = metricCategory(row);
      return h(NTag, { size: 'small', type: cat.type }, { default: () => cat.label });
    }
  },
  { title: '来源', key: 'dataSource', width: 150 },
  {
    title: '启用',
    key: 'status',
    width: 80,
    render: row =>
      h(NSwitch, {
        value: row.status === 1,
        disabled: !has('hr:performance:update'),
        onUpdateValue: (value: boolean) => {
          row.status = value ? 1 : 0;
          saveMetric(row);
        }
      })
  },
  {
    title: '权重',
    key: 'weight',
    width: 110,
    render: row =>
      h(NInputNumber, {
        value: row.weight,
        min: 0,
        max: 1,
        step: 0.01,
        precision: 4,
        disabled: !has('hr:performance:update'),
        onUpdateValue: value => {
          row.weight = Number(value || 0);
        }
      })
  },
  {
    title: '目标值',
    key: 'defaultTarget',
    width: 130,
    render: row =>
      h(NInputNumber, {
        value: row.defaultTarget,
        min: 0,
        precision: 2,
        disabled: !has('hr:performance:update'),
        onUpdateValue: value => {
          row.defaultTarget = Number(value || 0);
        }
      })
  },
  {
    title: '方向',
    key: 'direction',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'LOWER_BETTER' ? 'warning' : 'success' },
        { default: () => (row.direction === 'LOWER_BETTER' ? '越低越好' : '越高越好') }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      h(
        NButton,
        {
          size: 'small',
          type: 'primary',
          ghost: true,
          disabled: !has('hr:performance:update'),
          onClick: () => saveMetric(row)
        },
        { default: () => '保存' }
      )
  }
];

const summaryColumns: DataTableColumns<PerformanceSummary> = [
  { title: '员工', key: 'employeeName', width: 130 },
  { title: '工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '部门', key: 'deptName', width: 120, render: row => row.deptName || '-' },
  { title: '总分', key: 'totalScore', width: 90, render: row => Number(row.totalScore || 0).toFixed(2) },
  {
    title: '等级',
    key: 'grade',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.grade === 'A' ? 'success' : row.grade === 'D' ? 'error' : 'warning' },
        { default: () => row.grade }
      )
  },
  { title: '系数', key: 'coefficient', width: 90, render: row => Number(row.coefficient || 0).toFixed(2) },
  { title: '绩效基数', key: 'performanceBase', width: 120, render: row => money(row.performanceBase) },
  { title: '绩效工资', key: 'performanceAmount', width: 120, render: row => money(row.performanceAmount) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row => statusText(row.status)
  },
  {
    title: '操作',
    key: 'actions',
    width: 360,
    render: row =>
      h(
        NSpace,
        { size: 6, wrap: false },
        {
          default: () => {
            const buttons = [
              h(NButton, { size: 'small', onClick: () => openDetail(row) }, { default: () => '明细' })
            ];
            if (has('hr:performance:update')) {
              buttons.push(
                h(NButton, { size: 'small', secondary: true, onClick: () => openTargets(row) }, { default: () => '目标' })
              );
            }
            if (
              has('hr:performance:update')
              && (row.status === 'CALCULATED' || row.status === 'CONFIRMED')
            ) {
              buttons.push(
                h(NButton, { size: 'small', type: 'info', ghost: true, onClick: () => submitRow(row) }, { default: () => '提交审批' })
              );
            }
            if (has('hr:performance:update') && row.status === 'PENDING_APPROVAL') {
              buttons.push(
                h(NButton, { size: 'small', type: 'warning', ghost: true, onClick: () => withdrawRow(row) }, { default: () => '撤回审批' })
              );
            }
            if (has('hr:performance:update') && row.status === 'CALCULATED') {
              buttons.push(
                h(NButton, { size: 'small', type: 'primary', ghost: true, onClick: () => confirmRow(row) }, { default: () => '确认' })
              );
            }
            if (has('hr:performance:update') && row.status === 'CONFIRMED') {
              buttons.push(
                h(
                  NPopconfirm,
                  { onPositiveClick: () => lockRow(row) },
                  {
                    trigger: () =>
                      h(NButton, { size: 'small', type: 'success' }, { default: () => '锁定' }),
                    default: () => '锁定后将计入工资单绩效工资，且不会被重算覆盖，确认锁定？'
                  }
                )
              );
            }
            return buttons;
          }
        }
      )
  }
];

const scoreColumns: DataTableColumns<PerformanceScore> = [
  { title: '指标', key: 'metricName', minWidth: 120 },
  { title: '实际值', key: 'actualValue', width: 110, render: row => Number(row.actualValue || 0).toFixed(2) },
  { title: '目标值', key: 'targetValue', width: 110, render: row => Number(row.targetValue || 0).toFixed(2) },
  { title: '得分', key: 'score', width: 90, render: row => Number(row.score || 0).toFixed(2) },
  { title: '权重', key: 'weight', width: 90, render: row => Number(row.weight || 0).toFixed(2) },
  {
    title: '加权得分',
    key: 'weightedScore',
    width: 110,
    render: row => Number(row.weightedScore || 0).toFixed(2)
  }
];

function money(value: number | null | undefined) {
  return `¥${Number(value || 0).toFixed(2)}`;
}

async function loadMetrics() {
  const { data, error } = await fetchKpiMetrics();
  if (error) return;
  metrics.value = data || [];
}

async function loadSummaries() {
  loading.value = true;
  const { data, error } = await fetchKpiSummaries(period.value);
  loading.value = false;
  if (error) return;
  summaries.value = data || [];
}

async function saveMetric(row: PerformanceMetric) {
  const res = await updateKpiMetric(row.id, {
    weight: row.weight,
    defaultTarget: row.defaultTarget,
    direction: row.direction,
    status: row.status,
    remark: row.remark
  });
  if (!res.error) {
    message.success('指标已保存');
    await loadMetrics();
  }
}

async function generate() {
  generating.value = true;
  const res = await generateKpi(period.value);
  generating.value = false;
  if (res.error) return;
  message.success(`已生成 ${res.data ?? 0} 名员工的绩效`);
  await loadSummaries();
}

async function openDetail(row: PerformanceSummary) {
  const { data, error } = await fetchKpiSummary(row.employeeId, period.value);
  if (error || !data) return;
  detail.value = data;
  detailVisible.value = true;
}

function statusText(status: string) {
  return status === 'LOCKED'
    ? '已锁定'
    : status === 'CONFIRMED'
      ? '已确认'
      : status === 'PENDING_APPROVAL'
        ? '审批中'
        : '已计算';
}

async function submitRow(row: PerformanceSummary) {
  const res = await submitKpiApproval(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已提交审批');
  await loadSummaries();
}

async function withdrawRow(row: PerformanceSummary) {
  const res = await withdrawKpiApproval(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已撤回，可修改后重新提交');
  await loadSummaries();
}

async function confirmRow(row: PerformanceSummary) {
  const res = await confirmKpiSummary(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已确认');
  await loadSummaries();
}

async function lockRow(row: PerformanceSummary) {
  const res = await lockKpiSummary(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已锁定，工资单可计入绩效工资');
  await loadSummaries();
}

const batchBusy = ref(false);

async function batchConfirm() {
  batchBusy.value = true;
  const res = await confirmAllKpiSummaries(period.value);
  batchBusy.value = false;
  if (res.error) return;
  message.success(`已批量确认 ${res.data ?? 0} 人绩效`);
  await loadSummaries();
}

async function batchLock() {
  batchBusy.value = true;
  const res = await lockAllKpiSummaries(period.value);
  batchBusy.value = false;
  if (res.error) return;
  message.success(`已锁定 ${res.data ?? 0} 人绩效，锁定后生成工资单会自动计入绩效工资`);
  await loadSummaries();
}

async function openTargets(row: PerformanceSummary) {
  targetEmployee.value = row;
  const { data, error } = await fetchKpiTargets(row.employeeId, period.value);
  if (error) return;
  const values: Record<string, number> = {};
  metrics.value.forEach(metric => {
    const found = (data || []).find(item => item.metricCode === metric.code);
    values[metric.code] = found ? Number(found.targetValue) : Number(metric.defaultTarget || 0);
  });
  targetValues.value = values;
  targetVisible.value = true;
}

async function saveTargets() {
  if (!targetEmployee.value) return;
  targetSaving.value = true;
  const results = await Promise.all(
    metrics.value.map(metric =>
      saveKpiTarget({
        employeeId: targetEmployee.value!.employeeId,
        period: period.value,
        metricCode: metric.code,
        targetValue: Number(targetValues.value[metric.code] || 0)
      })
    )
  );
  targetSaving.value = false;
  if (results.some(result => result.error)) {
    message.error('部分目标保存失败');
    return;
  }
  message.success('员工目标已保存');
  targetVisible.value = false;
  await loadSummaries();
}

onMounted(async () => {
  await Promise.all([loadMetrics(), loadSummaries()]);
});
</script>

<template>
  <div class="flex-col-stretch gap-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="flex flex-wrap items-center gap-12px">
        <div class="text-16px font-500">绩效考核</div>
        <div class="flex-1"></div>
        <NInput v-model:value="period" class="w-140px" placeholder="yyyy-MM" />
        <NButton :loading="loading" @click="loadSummaries">查询</NButton>
        <NButton v-if="has('hr:performance:generate')" type="primary" :loading="generating" @click="generate">
          生成绩效
        </NButton>
        <template v-if="has('hr:performance:update')">
          <NButton secondary :loading="batchBusy" @click="batchConfirm">批量确认</NButton>
          <NButton secondary type="success" :loading="batchBusy" @click="batchLock">批量锁定已确认</NButton>
        </template>
      </div>
      <div class="mt-8px text-12px text-#888 leading-relaxed">
        绩效由「业绩指标 + 过程指标 + 考勤指标」按启用权重综合计分（非销售岗自动跳过销售业绩专用指标，剩余指标按权重归一化）；
        系数 0.5–1.5，绩效工资 = 薪资配置里的绩效基数 × 系数。<br />
        流程：生成绩效 →（确认 / 提交老板审批通过）→ <b>锁定</b> → 生成工资单时自动计入绩效工资。
        已锁定或审批中的绩效不会被重算覆盖；已启用迟到扣款的考勤组员工，迟到次数/分钟指标记 0，避免与工资扣款重复惩罚。
      </div>
    </NCard>

    <NCard v-if="has('hr:performance:update')" :bordered="false" title="指标与权重（业绩 / 过程 / 考勤）" class="card-wrapper">
      <NDataTable
        :columns="metricColumns"
        :data="metrics"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1050"
      />
    </NCard>

    <NCard :bordered="false" title="考核结果" class="card-wrapper">
      <NDataTable
        :columns="summaryColumns"
        :data="summaries"
        :loading="loading"
        :row-key="row => row.employeeId"
        :pagination="false"
        :scroll-x="1400"
      />
    </NCard>

    <NModal
      v-model:show="targetVisible"
      preset="card"
      :title="`员工目标 - ${targetEmployee?.employeeName || ''} ${period}`"
      style="width: 620px"
    >
      <div v-for="metric in metrics" :key="metric.code" class="mb-10px flex items-center gap-12px">
        <div class="w-200px text-13px">{{ metric.name }}</div>
        <NInputNumber v-model:value="targetValues[metric.code]" class="flex-1" :min="0" :precision="2" />
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="targetVisible = false">取消</NButton>
          <NButton type="primary" :loading="targetSaving" @click="saveTargets">保存目标</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="720">
      <NDrawerContent :title="`绩效明细 - ${detail?.employeeName || ''} ${period}`" closable>
        <template v-if="detail">
          <NSpace class="mb-12px">
            <NTag type="info">总分 {{ Number(detail.totalScore || 0).toFixed(2) }}</NTag>
            <NTag :type="detail.grade === 'A' ? 'success' : detail.grade === 'D' ? 'error' : 'warning'">
              {{ detail.grade }}
            </NTag>
            <NTag>系数 {{ Number(detail.coefficient || 0).toFixed(2) }}</NTag>
            <NTag>绩效工资 {{ money(detail.performanceAmount) }}</NTag>
          </NSpace>
          <NDataTable
            :columns="scoreColumns"
            :data="detail.scores"
            :row-key="row => row.metricCode"
            :pagination="false"
          />
        </template>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
